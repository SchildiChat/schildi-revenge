package chat.schildi.revenge.model

import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.UiState
import chat.schildi.revenge.compose.search.SearchProvider
import chat.schildi.revenge.flatMerge
import chat.schildi.revenge.model.userlist.UserListItem
import chat.schildi.revenge.model.userlist.matchesSearch
import co.touchlab.kermit.Logger
import io.element.android.libraries.matrix.api.core.MatrixPatterns
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.room.RoomMembershipState
import io.element.android.libraries.matrix.api.user.MatrixUser
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.channelFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.onStart
import kotlinx.coroutines.flow.shareIn
import kotlinx.coroutines.flow.stateIn
import shire.res.generated.resources.Res
import shire.res.generated.resources.hint_search_users
import kotlin.time.Duration.Companion.milliseconds

private const val MAX_RESULTS_PER_ACCOUNT = 50L

data class UserSearchResult(
    val sessionId: SessionId,
    val user: MatrixUser,
) : UserListItem {
    override val userId: UserId
        get() = user.userId
    override val displayName: String?
        get() = user.displayName
    override val avatarUrl: String?
        get() = user.avatarUrl
    override val membership: RoomMembershipState? = null
}

data class UserSearchState<T : UserListItem>(
    val results: ImmutableList<T>,
    val searchTerm: String,
    val isLoading: Boolean,
) {
    fun <R : UserListItem> map(transform: (T) -> R) = UserSearchState(
        results = results.map(transform).toPersistentList(),
        searchTerm = searchTerm,
        isLoading = isLoading,
    )
}

private data class AccountSearchState(
    val results: List<UserSearchResult>,
    val completedAt: Long?,
)

class UserSearchProvider(
    sessionIds: Flow<List<SessionId>>,
    scope: CoroutineScope,
    knownUsersFromContext: Flow<List<UserSearchResult>> = flowOf(emptyList()),
    roomListDataSource: RoomListDataSource = RevengeRoomListDataSource,
) : SearchProvider {
    private val log = Logger.withTag("UserSearch")

    private val searchTerm = MutableStateFlow<String?>(null)

    override val searchHint: ComposableStringHolder = Res.string.hint_search_users.toStringHolder()

    private val knownUsers = combine(
        knownUsersFromContext,
        roomListDataSource.dmContacts.onStart { emit(emptyList()) },
    ) { knownUsersFromContext, dmContacts ->
        knownUsersFromContext + dmContacts.map { UserSearchResult(it.sessionId, it.user) }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Lazily, emptyList())

    @OptIn(ExperimentalCoroutinesApi::class)
    val state = searchTerm.flatMapLatest { searchTerm ->
        if (searchTerm.isNullOrBlank()) {
            flowOf(null)
        } else {
            channelFlow<UserSearchState<UserSearchResult>?> {
                val query = searchTerm.trim()
                val lowercaseQuery = query.lowercase()
                val accountSearches = mutableMapOf<SessionId, Flow<AccountSearchState>>()
                sessionIds.distinctUntilChanged().flatMerge(
                    map = { sessionId ->
                        val accountSearch = accountSearches.getOrPut(sessionId) {
                            searchUsers(sessionId, query).shareIn(this, SharingStarted.Lazily, replay = 1)
                        }
                        combine(accountSearch, knownUsers) { accountState, users ->
                            val matchingUsers = users.filter {
                                it.sessionId == sessionId && it.matchesSearch(lowercaseQuery)
                            }
                            // Zero timestamp to sort known users before any server results
                            listOf(AccountSearchState(matchingUsers, completedAt = 0), accountState)
                        }
                    },
                    merge = { states ->
                        val accountStates = states.asIterable().flatten()
                        val resultsByCompletion = accountStates.sortedBy { it.completedAt ?: Long.MAX_VALUE }.flatMap { it.results }
                        UserSearchState(
                            results = resultsByCompletion
                                .distinctBy { Pair(it.sessionId, it.userId) }
                                .sortedByDescending { it.userId.value == query }
                                .toPersistentList(),
                            searchTerm = searchTerm,
                            isLoading = accountStates.any { it.completedAt == null },
                        )
                    },
                    onEmpty = { UserSearchState(persistentListOf<UserSearchResult>(), searchTerm, isLoading = false) },
                ).collect(::send)
            }
        }
    }
        .flowOn(Dispatchers.Default)
        .stateIn(scope, SharingStarted.Lazily, null)

    private fun searchUsers(sessionId: SessionId, query: String) = flow {
        // Not all users are listed in the user directory, so always allow finding users by their full ID
        val exactUser = query.takeIf(MatrixPatterns::isUserId)?.let {
            UserSearchResult(sessionId, MatrixUser(UserId(it)))
        }
        emit(AccountSearchState(listOfNotNull(exactUser), completedAt = null))
        // Debounce server requests
        delay(500.milliseconds)
        val results = UiState.currentClientFor(sessionId)
            ?.searchUsers(query, MAX_RESULTS_PER_ACCOUNT)
            ?.onFailure { log.e("Failed to search users for $sessionId", it) }
            ?.getOrNull()
            ?.results
            .orEmpty()
            .map { UserSearchResult(sessionId, it) }
        emit(
            AccountSearchState(
                results = results + listOfNotNull(exactUser),
                completedAt = System.currentTimeMillis(),
            )
        )
    }

    override fun onSearchType(query: String) {
        searchTerm.value = query
    }
    override fun onSearchEnter(query: String) = onSearchType(query)
    override fun onSearchCleared() {
        searchTerm.value = null
    }
}
