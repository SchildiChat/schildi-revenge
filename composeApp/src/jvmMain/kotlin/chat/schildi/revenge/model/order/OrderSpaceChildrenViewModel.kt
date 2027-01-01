package chat.schildi.revenge.model.order

import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.TitleProvider
import chat.schildi.revenge.UiState
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.AppMessage
import chat.schildi.revenge.actions.FlatMergedKeyboardActionProvider
import chat.schildi.revenge.compose.destination.order.OrderActionProvider
import chat.schildi.revenge.model.LoadCheckPoint
import chat.schildi.revenge.model.LoadStateHolder
import chat.schildi.revenge.model.RoomActionProvider
import chat.schildi.revenge.model.SpaceActionProvider
import chat.schildi.revenge.model.asCheckpointLoadedOrFailed
import chat.schildi.revenge.model.spaces.RevengeSpaceListDataSource
import chat.schildi.revenge.model.spaces.SpaceListDataSource
import chat.schildi.revenge.model.spaces.SpaceOrder
import chat.schildi.revenge.model.spaces.SpaceOrderUtils
import chat.schildi.revenge.model.spaces.findHierarchical
import chat.schildi.revenge.model.withSpaceOrder
import chat.schildi.revenge.util.matrix.updateRoomState
import co.touchlab.kermit.Logger
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.room.RoomInfo
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_reorder_spaces
import shire.res.generated.resources.dual_title_format_colon
import shire.res.generated.resources.failed_to_resolve_room
import kotlin.collections.map

class OrderSpaceChildrenViewModel(
    override val sessionId: SessionId,
    val roomId: RoomId,
) : OrderViewModel<RoomId>(saveNonSuspend = false), TitleProvider {

    private val log = Logger.withTag("OrderSpaceChildren")

    override val showsAvatars = true

    private val loadStateHolder = LoadStateHolder(
        LoadCheckPoint.Client(sessionId),
        LoadCheckPoint.Room,
    )
    val loadState = loadStateHolder.state

    private val client = UiState.selectClient(sessionId, viewModelScope, loadStateHolder)
    private val room = client.map {
        it?.getRoom(roomId).also {
            loadStateHolder.set(LoadCheckPoint.Room, it.asCheckpointLoadedOrFailed())
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val space = RevengeSpaceListDataSource.allSpacesHierarchical.map {
        it.findHierarchical {
            it is SpaceListDataSource.SpaceHierarchyItem
                    && it.room.key.roomId == roomId
                    && it.sessionIds.contains(sessionId)
        } as? SpaceListDataSource.SpaceHierarchyItem
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val childSpaces = space.map { it?.spaces }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val observedServerEchos = MutableStateFlow<ImmutableList<SpaceListDataSource.SpaceHierarchyItem>?>(null)

    val roomSummary = space.map {
        it?.mergedRooms?.find { it.sessionId == sessionId } ?: it?.room
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    override val windowTitle: StateFlow<ComposableStringHolder?> = space.map {
        windowTitle(it?.room?.summary?.info)
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    init {
        combine(childSpaces, pendingChanges, writeInProgress) { spaces, pending, writing ->
            if (pending.isNotEmpty() || writing.isNotEmpty()) {
                log.d { "Skip space source update writes are pending" }
                return@combine null
            }
            spaces
        }.filterNotNull().distinctUntilChanged().onEach { spaces ->
            orderItemsLocalEcho.emit(
                spaces.map {
                    // Technically we can also re-order child rooms we're not part of, as long as we
                    // have state event permissions to the parent space
                    val preferredRoom = it.mergedRooms.find { it.sessionId == sessionId } ?: it.room
                    OrderItem(
                        id = preferredRoom.summary.roomId,
                        title = (preferredRoom.summary.info.name ?: preferredRoom.summary.roomId.value).toStringHolder(),
                        description = preferredRoom.summary.info.topic?.toStringHolder(),
                        avatar = preferredRoom.summary.info.avatarUrl?.let(::MediaSource),
                        sessionId = preferredRoom.sessionId,
                        sourceOrderKey = it.order.order,
                    )
                }.toPersistentList()
            )
            observedServerEchos.emit(spaces)
        }.launchIn(viewModelScope)
    }

    override suspend fun persistMove(
        context: ActionContext,
        changes: List<Pair<RoomId, Int>>
    ) {
        val room = room.value ?: run {
            context.publishMessage(
                AppMessage(Res.string.failed_to_resolve_room.toStringHolder(), isError = true)
            )
            return
        }
        val originalSpaces = observedServerEchos.value?.map {
            it.room.key.roomId to it.order.order
        } ?: run {
            context.publishMessage(
                AppMessage(Res.string.failed_to_resolve_room.toStringHolder(), isError = true)
            )
            return
        }
        val commands = SpaceOrderUtils.orderCommandsForMoves(originalSpaces, changes)
        commands.forEach { [roomId, order] ->
            val result = room.updateRoomState("m.space.child", roomId.value) {
                // Only set order for valid space children
                if (it.isNullOrEmpty()) {
                    log.e("Tried to re-order space $roomId that's not actually a child of ${this.roomId}")
                    it
                } else {
                    it.withSpaceOrder(order)
                }
            }
            if (result is ActionResult.Failure) {
                context.publishMessage(
                    AppMessage(result.message.toStringHolder(), isError = true)
                )
            }
        }
    }

    override fun getItemKeyboardActionProvider(item: OrderItem<RoomId>) = FlatMergedKeyboardActionProvider(
        listOf(
            getKeyboardActionProviderForOrderItem(item),
            SpaceActionProvider(
                sessionId = sessionId,
                roomId = item.id,
                order = SpaceOrder.SpaceChild(
                    order = item.sourceOrderKey,
                    parentSpaceId = roomId,
                    canEdit = true,
                ),
                peekClient = { client.value },
            ),
            RoomActionProvider(
                sessionId = sessionId,
                roomId = roomId,
                isInvite = false,
                peekClient = { client.value },
                peekRoom = null,
            ),
        ),
    )

    override fun verifyDestination(destination: Destination): Boolean {
        return destination is Destination.OrderSpaceChildren &&
                destination.sessionId == sessionId &&
                destination.roomId == roomId
    }

    companion object {
        fun factory(
            sessionId: SessionId,
            roomId: RoomId,
        ) = viewModelFactory {
            initializer {
                OrderSpaceChildrenViewModel(sessionId, roomId)
            }
        }

        fun windowTitle(
            roomInfo: RoomInfo?,
        ): ComposableStringHolder {
            return roomInfo?.name?.let {
                Res.string.dual_title_format_colon.toStringHolder(
                    Res.string.action_reorder_spaces.toStringHolder(),
                )
            } ?: Res.string.action_reorder_spaces.toStringHolder()
        }
    }
}
