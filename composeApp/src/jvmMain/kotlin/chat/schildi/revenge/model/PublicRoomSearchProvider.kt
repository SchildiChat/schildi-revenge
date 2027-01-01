package chat.schildi.revenge.model

import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.UiState
import chat.schildi.revenge.compose.search.SearchProvider
import chat.schildi.revenge.flatMerge
import co.touchlab.kermit.Logger
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.MatrixPatterns
import io.element.android.libraries.matrix.api.core.RoomAlias
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.toRoomIdOrAlias
import io.element.android.libraries.matrix.api.roomdirectory.RoomDescription
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.onSubscription
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import shire.res.generated.resources.Res
import shire.res.generated.resources.hint_search_public_rooms
import kotlin.time.Duration
import kotlin.time.Duration.Companion.milliseconds

private const val PAGE_SIZE = 50

data class PublicRoomSearchResult(
    val sessionId: SessionId,
    val roomId: RoomId,
    val name: String?,
    val topic: String?,
    val alias: RoomAlias?,
    val avatarUrl: String?,
    val numberOfMembers: Long,
) {
    val displayName: String
        get() = name ?: alias?.value ?: roomId.value
}

data class PublicRoomSearchState(
    val results: ImmutableList<PublicRoomSearchResult>,
    val searchTerm: String,
    val isLoading: Boolean,
    val canLoadMore: Boolean,
    val hasFailures: Boolean,
)

private data class DirectoryState(
    val rooms: List<PublicRoomSearchResult> = emptyList(),
    val status: DirectoryStatus,
)

private enum class DirectoryStatus {
    LOADING,
    CAN_LOAD_MORE,
    COMPLETE,
    FAILED,
}

private data class AliasLookupState(
    val room: PublicRoomSearchResult? = null,
    val isLoading: Boolean = false,
)

private data class AccountPublicRoomSearchState(
    val aliasLookup: AliasLookupState = AliasLookupState(),
    val directory: DirectoryState,
)

class PublicRoomSearchProvider(
    private val sessionIds: Flow<List<SessionId>>,
    scope: CoroutineScope,
) : SearchProvider {
    private val log = Logger.withTag("PublicRoomSearch")

    private val searchTerm = MutableStateFlow<String?>(null)
    private val loadMoreRequests = MutableSharedFlow<Unit>(extraBufferCapacity = 1)

    override val searchHint: ComposableStringHolder = Res.string.hint_search_public_rooms.toStringHolder()

    @OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
    val state = searchTerm
        .debounce { if (it.isNullOrBlank()) Duration.ZERO else 500.milliseconds }
        .flatMapLatest { searchTerm ->
            if (searchTerm == null) {
                flowOf(null)
            } else {
                channelFlow<PublicRoomSearchState?> {
                    val query = searchTerm.trim()
                    val accountSearches = mutableMapOf<SessionId, Flow<AccountPublicRoomSearchState>>()
                    var orderedRooms = emptyList<PublicRoomSearchResult>()
                    sessionIds.distinctUntilChanged().flatMerge(
                        map = { sessionId ->
                            accountSearches.getOrPut(sessionId) {
                                searchRooms(sessionId, query).shareIn(this, SharingStarted.Lazily, replay = 1)
                            }
                        },
                        merge = { states ->
                            val loadedRooms = states.flatMapTo(mutableSetOf()) { it.directory.rooms }
                            // Keep already shown rooms in place when other accounts load more
                            orderedRooms = (orderedRooms.filter { it in loadedRooms } + loadedRooms).distinct()
                            PublicRoomSearchState(
                                results = (states.mapNotNull { it.aliasLookup.room } + orderedRooms)
                                    .distinctBy { Pair(it.sessionId, it.roomId) }
                                    .toPersistentList(),
                                searchTerm = searchTerm,
                                isLoading = states.any {
                                    it.aliasLookup.isLoading || it.directory.status == DirectoryStatus.LOADING
                                },
                                canLoadMore = states.any { it.directory.status == DirectoryStatus.CAN_LOAD_MORE },
                                hasFailures = states.any { it.directory.status == DirectoryStatus.FAILED },
                            )
                        },
                        onEmpty = {
                            PublicRoomSearchState(
                                results = persistentListOf(),
                                searchTerm = searchTerm,
                                isLoading = false,
                                canLoadMore = false,
                                hasFailures = false,
                            )
                        },
                    ).collect(::send)
                }
            }
        }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Lazily, null)

    private fun searchRooms(sessionId: SessionId, query: String) = flow {
        val client = UiState.currentClientFor(sessionId)
        if (client == null) {
            emit(AccountPublicRoomSearchState(directory = DirectoryState(status = DirectoryStatus.FAILED)))
        } else {
            emitAll(combine(findRoomByAlias(client, query), searchDirectory(client, query), ::AccountPublicRoomSearchState))
        }
    }

    private fun searchDirectory(client: MatrixClient, query: String) = channelFlow {
        val directory = client.roomDirectoryService.createRoomDirectoryList(this)
        val status = MutableStateFlow(DirectoryStatus.LOADING)
        launch {
            var result = directory.filter(query.takeIf(String::isNotEmpty), PAGE_SIZE, viaServerName = null)
            while (result.isSuccess && directory.state.first().hasMoreToLoad) {
                loadMoreRequests
                    .onSubscription { status.value = DirectoryStatus.CAN_LOAD_MORE }
                    .first { client.sessionId in sessionIds.first() }
                status.value = DirectoryStatus.LOADING
                result = directory.loadMore()
            }
            status.value = result.fold(
                onSuccess = { DirectoryStatus.COMPLETE },
                onFailure = {
                    log.e("Failed to load public rooms for ${client.sessionId}", it)
                    DirectoryStatus.FAILED
                },
            )
        }
        val rooms = directory.state
            .map { it.items }
            .distinctUntilChanged()
            .map { items -> items.map { it.toSearchResult(client.sessionId) } }
            .onStart { emit(emptyList()) }
        combine(rooms, status, ::DirectoryState).collect(::send)
    }

    private fun findRoomByAlias(client: MatrixClient, query: String) = flow {
        if (!MatrixPatterns.isRoomAlias(query)) {
            emit(AliasLookupState())
            return@flow
        }
        emit(AliasLookupState(isLoading = true))
        val alias = RoomAlias(query)
        val room = client.getRoomPreview(alias.toRoomIdOrAlias(), emptyList())
            .onFailure { log.w("Failed to find room by alias for ${client.sessionId}", it) }
            .getOrNull()
            ?.use { it.previewInfo }
            ?.let {
                PublicRoomSearchResult(
                    sessionId = client.sessionId,
                    roomId = it.roomId,
                    name = it.name,
                    topic = it.topic,
                    alias = it.canonicalAlias ?: alias,
                    avatarUrl = it.avatarUrl,
                    numberOfMembers = it.numberOfJoinedMembers,
                )
            }
        emit(AliasLookupState(room))
    }

    private fun RoomDescription.toSearchResult(sessionId: SessionId) = PublicRoomSearchResult(
        sessionId = sessionId,
        roomId = roomId,
        name = name,
        topic = topic,
        alias = alias,
        avatarUrl = avatarUrl,
        numberOfMembers = numberOfMembers,
    )

    fun loadMore() {
        loadMoreRequests.tryEmit(Unit)
    }

    override fun onSearchType(query: String) {
        searchTerm.value = query
    }
    override fun onSearchEnter(query: String) = onSearchType(query)
    override fun onSearchCleared() {
        searchTerm.value = null
    }
}
