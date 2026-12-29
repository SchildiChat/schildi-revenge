package chat.schildi.revenge.model

import chat.schildi.matrixsdk.ROOM_ACCOUNT_DATA_SPACE_ORDER
import chat.schildi.revenge.GlobalActionsScope
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.KeyboardActionProvider
import chat.schildi.revenge.actions.execute
import chat.schildi.revenge.actions.launchActionAsync
import chat.schildi.revenge.actions.orActionValidationError
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.config.keybindings.KeyTrigger
import chat.schildi.revenge.config.keybindings.SpaceCatchAllInviteMode
import chat.schildi.revenge.config.keybindings.SpaceCatchAllMode
import chat.schildi.revenge.model.spaces.SpaceOrder
import chat.schildi.revenge.model.spaces.SpaceOrderUtils
import chat.schildi.revenge.preferences.RevengePrefs
import chat.schildi.revenge.util.matrix.updateRoomAccountData
import chat.schildi.revenge.util.matrix.updateRoomState
import chat.schildi.revenge.util.tryOrNull
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.room.JoinedRoom
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive

class SpaceActionProvider(
    val sessionId: SessionId,
    val roomId: RoomId,
    val order: SpaceOrder,
    val peekClient: suspend () -> MatrixClient?,
) : KeyboardActionProvider<Action.Space> {
    override fun getPossibleActions() = Action.Space.entries.toSet().let {
        if (order.canEdit) {
            it
        } else {
            it - Action.Space.SetSortOrder
        }
    }

    override fun ensureActionType(action: Action) = action as? Action.Space

    override fun handleNavigationModeEvent(
        context: ActionContext,
        key: KeyTrigger
    ): ActionResult {
        val keyConfig = context.keybindingConfig ?: return ActionResult.NoMatch
        return keyConfig.space.execute(context, key, ::handleAction)
    }

    override fun handleAction(
        context: ActionContext,
        action: Action.Space,
        args: List<String>
    ): ActionResult {
        return context.launchActionAsync(
            actionName = action.name,
            scope = GlobalActionsScope,
            context = Dispatchers.IO,
        ) {
            val client = peekClient() ?: return@launchActionAsync ActionResult.Failure("Client not ready")

            when (action) {
                Action.Space.CopySortOrder -> context.copyToClipboard(order.order ?: "null")
                Action.Space.SetSortOrder -> {
                    val newOrder = args.firstOrNull()
                    if (newOrder != null && newOrder.length > SpaceOrderUtils.MAX_ORDER_LENGTH) {
                        return@launchActionAsync ActionResult.Malformed("Order must not exceed ${SpaceOrderUtils.MAX_ORDER_LENGTH} characters")
                    }
                    when (order) {
                        is SpaceOrder.AccountData -> client.updateRoomAccountData(roomId, ROOM_ACCOUNT_DATA_SPACE_ORDER) {
                            JsonObject(it.orEmpty()).withSpaceOrder(newOrder)
                        }
                        is SpaceOrder.SpaceChild -> client.withJoinedRoom(order.parentSpaceId) { parent ->
                            parent.updateRoomState("m.space.child", roomId.value) {
                                // Only set order for valid space children
                                if (it.isNullOrEmpty()) {
                                    it
                                } else {
                                    it.withSpaceOrder(newOrder)
                                }
                            }
                        }
                        is SpaceOrder.ScPrefs -> {
                            if (newOrder == null) {
                                RevengePrefs.clearSetting(order.pref)
                            } else {
                                RevengePrefs.setSetting(order.pref, newOrder)
                            }
                            ActionResult.Success()
                        }
                    }
                }
                Action.Space.SetCatchAll -> client.withJoinedRoom { room ->
                    val enable = args.firstOrNull()?.let { it.toBooleanStrictOrNull()?.orActionValidationError() } ?: true
                    room.updateRoomState("de.spiritcroc.space.catch_all", "") {
                        if (enable) {
                            it.orEmpty().toMutableMap().apply {
                                set("include_orphans", JsonPrimitive(true))
                            }.let(::JsonObject)
                        } else {
                            JsonObject(emptyMap())
                        }
                    }
                }
                Action.Space.SetCatchAllFilterMode -> client.withJoinedRoom { room ->
                    val rawMode = args.firstOrNull()
                    val mode = if (rawMode == null) SpaceCatchAllMode.All else tryOrNull { SpaceCatchAllMode.valueOf(rawMode) }.orActionValidationError()
                    room.updateRoomState("de.spiritcroc.space.catch_all", "") {
                        it.orEmpty().toMutableMap().apply {
                            when (mode) {
                                SpaceCatchAllMode.All -> {
                                    remove("filter_is_dm")
                                }
                                SpaceCatchAllMode.Dms -> {
                                    set("filter_is_dm", JsonPrimitive(true))
                                }
                                SpaceCatchAllMode.Groups -> {
                                    set("filter_is_dm", JsonPrimitive(false))
                                }
                            }
                        }.let(::JsonObject)
                    }
                }
                Action.Space.SetCatchAllInviteFilterMode -> client.withJoinedRoom { room ->
                    val rawMode = args.firstOrNull()
                    val mode = if (rawMode == null) SpaceCatchAllInviteMode.All else tryOrNull { SpaceCatchAllInviteMode.valueOf(rawMode) }.orActionValidationError()
                    room.updateRoomState("de.spiritcroc.space.catch_all", "") {
                        it.orEmpty().toMutableMap().apply {
                            when (mode) {
                                SpaceCatchAllInviteMode.All -> {
                                    remove("filter_is_invite")
                                }
                                SpaceCatchAllInviteMode.Invites -> {
                                    set("filter_is_invite", JsonPrimitive(true))
                                }
                                SpaceCatchAllInviteMode.NonInvites -> {
                                    set("filter_is_invite", JsonPrimitive(false))
                                }
                            }
                        }.let(::JsonObject)
                    }
                }
            }
        }
    }

    private suspend fun MatrixClient.withJoinedRoom(
        roomId: RoomId = this@SpaceActionProvider.roomId,
        block: suspend (JoinedRoom) -> ActionResult,
    ): ActionResult {
        val room = getJoinedRoom(roomId) ?: return ActionResult.Failure("Room not ready")
        return room.use { block(it) }
    }
}

class PseudoSpaceActionProvider(
    val order: SpaceOrder.ScPrefs,
) : KeyboardActionProvider<Action.Space> {
    override fun getPossibleActions() = setOf(
        Action.Space.CopySortOrder,
        Action.Space.SetSortOrder,
    )

    override fun ensureActionType(action: Action) = action as? Action.Space

    override fun handleNavigationModeEvent(
        context: ActionContext,
        key: KeyTrigger
    ): ActionResult {
        val keyConfig = context.keybindingConfig ?: return ActionResult.NoMatch
        return keyConfig.space.execute(context, key, ::handleAction)
    }

    override fun handleAction(
        context: ActionContext,
        action: Action.Space,
        args: List<String>
    ): ActionResult {
        return when (action) {
            Action.Space.CopySortOrder -> context.copyToClipboard(order.order ?: "null")
            Action.Space.SetSortOrder -> {
                context.launchActionAsync(
                    actionName = action.name,
                    scope = GlobalActionsScope,
                ) {
                    val newOrder = args.firstOrNull()
                    if (newOrder != null && newOrder.length > SpaceOrderUtils.MAX_ORDER_LENGTH) {
                        return@launchActionAsync ActionResult.Malformed("Order must not exceed ${SpaceOrderUtils.MAX_ORDER_LENGTH} characters")
                    }
                    if (newOrder == null) {
                        RevengePrefs.clearSetting(order.pref)
                    } else {
                        RevengePrefs.setSetting(order.pref, newOrder)
                    }
                    ActionResult.Success()
                }
            }
            else -> ActionResult.Inapplicable
        }
    }
}


internal fun JsonObject.withSpaceOrder(order: String?) = JsonObject(
    toMutableMap().apply {
        if (order == null) {
            remove("order")
        } else {
            set("order", JsonPrimitive(order))
        }
    }
)
