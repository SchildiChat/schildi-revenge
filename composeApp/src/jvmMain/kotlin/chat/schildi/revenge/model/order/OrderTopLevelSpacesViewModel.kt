package chat.schildi.revenge.model.order

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.lifecycle.viewModelScope
import chat.schildi.lib.preferences.ScPref
import chat.schildi.matrixsdk.ROOM_ACCOUNT_DATA_SPACE_ORDER
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.RevengeAppGraph
import chat.schildi.revenge.UiState
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.AppMessage
import chat.schildi.revenge.actions.FlatMergedKeyboardActionProvider
import chat.schildi.revenge.actions.toActionResult
import chat.schildi.revenge.model.PseudoSpaceActionProvider
import chat.schildi.revenge.model.RoomActionProvider
import chat.schildi.revenge.model.SpaceActionProvider
import chat.schildi.revenge.model.spaces.RevengeSpaceListDataSource
import chat.schildi.revenge.model.spaces.SpaceListDataSource
import chat.schildi.revenge.model.spaces.SpaceOrder
import chat.schildi.revenge.model.spaces.SpaceOrderUtils
import chat.schildi.revenge.model.spaces.mergeSpaceHierarchy
import chat.schildi.revenge.model.withSpaceOrder
import chat.schildi.revenge.preferences.RevengePrefs
import chat.schildi.revenge.util.matrix.updateRoomAccountData
import co.touchlab.kermit.Logger
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.media.MediaSource
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.serialization.json.JsonObject
import shire.res.generated.resources.Res
import shire.res.generated.resources.hint_pseudo_space
import shire.res.generated.resources.pseudo_space_accounts_summary
import shire.res.generated.resources.pseudo_space_accounts_title
import kotlin.collections.map
import kotlin.collections.orEmpty

sealed interface TopLevelSpaceOrderKey {
    val renderKey: String
    data class RealSpace(
        val sessionId: SessionId,
        val roomId: RoomId,
    ) : TopLevelSpaceOrderKey {
        override val renderKey: String
            get() = "space/$sessionId/$roomId"
    }
    data class PseudoSpace(
        val orderPref: ScPref<String>,
    ) : TopLevelSpaceOrderKey {
        override val renderKey: String
            get() = "pseudo/${orderPref.sKey}"
    }
}

class OrderTopLevelSpacesViewModel : OrderViewModel<TopLevelSpaceOrderKey>(saveNonSuspend = false) {

    private val log = Logger.withTag("OrderTopLevelSpaces")

    override val sessionId = null
    override val showsAvatars = true

    private val spaces = combine(
        RevengeSpaceListDataSource.allSpacesHierarchical,
        UiState.sessionIdComparator,
    ) { spaces, sessionIdComparator ->
        spaces.mergeSpaceHierarchy(sessionIdComparator)
    }.flowOn(Dispatchers.Default).stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val observedServerEchos = MutableStateFlow<List<OrderItem<TopLevelSpaceOrderKey>>?>(null)

    init {
        combine(spaces, pendingChanges, writeInProgress) { spaces, pending, writing ->
            if (pending.isNotEmpty() || writing.isNotEmpty()) {
                log.d { "Skip space source update writes are pending" }
                return@combine null
            }
            spaces?.filter {
                (it as? SpaceListDataSource.PseudoSpaceItem)?.enabled != false
            }
        }.filterNotNull().distinctUntilChanged().onEach { spaces ->
            val mapped = spaces.toOrderItems().toPersistentList()
            orderItemsLocalEcho.emit(mapped)
            observedServerEchos.emit(mapped)
        }.launchIn(viewModelScope)
    }

    override suspend fun persistMove(
        context: ActionContext,
        changes: List<Pair<TopLevelSpaceOrderKey, Int>>
    ) {
        val originalSpaces = observedServerEchos.value?.map {
            it.id to it.sourceOrderKey
        } ?: return
        val commands = SpaceOrderUtils.orderCommandsForMoves(originalSpaces, changes)
        commands.forEach { [key, order] ->
            val result = persistOrder(key, order)
            if (result is ActionResult.Failure) {
                context.publishMessage(
                    AppMessage(result.message.toStringHolder(), isError = true)
                )
            }
        }
    }

    private suspend fun persistOrder(key: TopLevelSpaceOrderKey, order: String): ActionResult {
        return when (key) {
            is TopLevelSpaceOrderKey.RealSpace -> {
                val client = RevengeAppGraph.sessionCache.getOrRestore(key.sessionId)
                    .onFailure {
                        return it.toActionResult()
                    }
                    .getOrNull() ?: return ActionResult.Failure("Failed to get client for ${key.sessionId}")
                client.updateRoomAccountData(key.roomId, ROOM_ACCOUNT_DATA_SPACE_ORDER) {
                    JsonObject(it.orEmpty()).withSpaceOrder(order)
                }
            }
            is TopLevelSpaceOrderKey.PseudoSpace -> {
                RevengePrefs.setSetting(key.orderPref, order)
                ActionResult.Success()
            }
        }
    }

    override fun getItemKeyboardActionProvider(item: OrderItem<TopLevelSpaceOrderKey>) = FlatMergedKeyboardActionProvider(
        listOfNotNull(
            getKeyboardActionProviderForOrderItem(item),
            when (item.id) {
                is TopLevelSpaceOrderKey.RealSpace -> {
                    SpaceActionProvider(
                        sessionId = item.id.sessionId,
                        roomId = item.id.roomId,
                        order = SpaceOrder.AccountData(
                            order = item.sourceOrderKey,
                            sessionId = item.id.sessionId,
                        ),
                        peekClient = { RevengeAppGraph.sessionCache.getOrRestore(item.id.sessionId).getOrNull() },
                    )
                }
                is TopLevelSpaceOrderKey.PseudoSpace -> {
                    PseudoSpaceActionProvider(
                        order = SpaceOrder.ScPrefs(
                            order = item.sourceOrderKey,
                            pref = item.id.orderPref,
                        )
                    )
                }
            },
            (item.id as? TopLevelSpaceOrderKey.RealSpace)?.let {
                RoomActionProvider(
                    sessionId = item.id.sessionId,
                    roomId = item.id.roomId,
                    isInvite = false,
                    peekClient = { RevengeAppGraph.sessionCache.getOrRestore(item.id.sessionId).getOrNull() },
                    peekRoom = null,
                )
            },
        ),
    )

    fun List<SpaceListDataSource.AbstractSpaceHierarchyItem>.toOrderItems() = map { space ->
        when (space) {
            is SpaceListDataSource.SpaceHierarchyItem -> {
                val id = TopLevelSpaceOrderKey.RealSpace(
                    sessionId = space.room.sessionId,
                    roomId = space.room.key.roomId,
                )
                OrderItem<TopLevelSpaceOrderKey>(
                    id = id,
                    title = (space.room.summary.info.name ?: space.room.summary.roomId.value).toStringHolder(),
                    description = space.room.summary.info.topic?.toStringHolder(),
                    avatar = space.room.summary.info.avatarUrl?.let(::MediaSource),
                    sessionId = space.room.sessionId,
                    renderKey = id.renderKey,
                    sourceOrderKey = space.order.order,
                )
            }
            is SpaceListDataSource.SessionIdPseudoSpaceItem -> {
                // Special handling for accounts pseudo spaces: one pref for all, so don't render individual ones
                val id = TopLevelSpaceOrderKey.PseudoSpace(
                    orderPref = space.order.pref,
                )
                OrderItem<TopLevelSpaceOrderKey>(
                    id = id,
                    title = Res.string.pseudo_space_accounts_title.toStringHolder(),
                    description = Res.string.pseudo_space_accounts_summary.toStringHolder(),
                    icon = Icons.Filled.AccountCircle,
                    sessionId = null,
                    renderKey = id.renderKey,
                    sourceOrderKey = space.order.order,
                )
            }
            is SpaceListDataSource.PseudoSpaceItem -> {
                val id = TopLevelSpaceOrderKey.PseudoSpace(
                    orderPref = space.order.pref,
                )
                OrderItem<TopLevelSpaceOrderKey>(
                    id = id,
                    title = space.name,
                    description = Res.string.hint_pseudo_space.toStringHolder(),
                    avatar = (space.icon as? SpaceListDataSource.PseudoSpaceIconSource.Avatar)?.url?.let(::MediaSource),
                    icon = (space.icon as? SpaceListDataSource.PseudoSpaceIconSource.Icon)?.icon,
                    sessionId = (space.icon as? SpaceListDataSource.PseudoSpaceIconSource.Avatar)?.sessionId,
                    renderKey = id.renderKey,
                    sourceOrderKey = space.order.order,
                )
            }
        }
    }.distinctBy { it.id }
}
