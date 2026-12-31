package chat.schildi.revenge.model

import chat.schildi.matrixsdk.ROOM_ACCOUNT_DATA_PERSONAL_ROOM_NAME
import chat.schildi.matrixsdk.RoomNamePrivateContent
import chat.schildi.revenge.GlobalActionsScope
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.KeyboardActionProvider
import chat.schildi.revenge.actions.execute
import chat.schildi.revenge.actions.formatEventContentDump
import chat.schildi.revenge.actions.launchActionAsync
import chat.schildi.revenge.actions.mapActionResult
import chat.schildi.revenge.actions.orActionValidationError
import chat.schildi.revenge.actions.parseRoomStateSnapshot
import chat.schildi.revenge.actions.runWithMessage
import chat.schildi.revenge.actions.toActionResult
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.StringResourceHolder
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.UiState
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.config.keybindings.ActionArgumentPrimitive
import chat.schildi.revenge.config.keybindings.ActionRoomNotificationSetting
import chat.schildi.revenge.config.keybindings.KeyTrigger
import chat.schildi.revenge.model.invites.SeenInvitesStore
import chat.schildi.revenge.notification.platformDismissNotification
import chat.schildi.revenge.toPrettyJson
import chat.schildi.revenge.util.matrix.updateAccountData
import co.touchlab.kermit.Logger
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomAlias
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.core.toRoomIdOrAlias
import io.element.android.libraries.matrix.api.room.BaseRoom
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.room.JoinedRoom
import io.element.android.libraries.matrix.api.room.RoomMember
import io.element.android.libraries.matrix.api.room.RoomMembershipState
import io.element.android.libraries.matrix.api.room.RoomNotificationMode
import io.element.android.libraries.matrix.api.room.powerlevels.UserRoleChange
import io.element.android.libraries.matrix.api.room.roomMembers
import io.element.android.libraries.matrix.api.timeline.ReceiptType
import kotlinx.coroutines.Dispatchers
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonPrimitive
import org.matrix.rustcomponents.sdk.matrixRoomAliasPermalink
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_ban
import shire.res.generated.resources.action_ban_user_prompt
import shire.res.generated.resources.action_deny_knock
import shire.res.generated.resources.action_deny_knock_prompt
import shire.res.generated.resources.action_kick
import shire.res.generated.resources.action_kick_user_prompt
import shire.res.generated.resources.action_leave
import shire.res.generated.resources.action_leave_room_prompt
import shire.res.generated.resources.action_leave_unnamed_room_prompt
import shire.res.generated.resources.action_reject
import shire.res.generated.resources.action_reject_room_invite_prompt
import shire.res.generated.resources.action_report
import shire.res.generated.resources.action_report_event_prompt
import shire.res.generated.resources.action_report_room_prompt
import shire.res.generated.resources.action_unban
import shire.res.generated.resources.action_unban_user_prompt
import shire.res.generated.resources.action_uninvite
import shire.res.generated.resources.action_uninvite_user_prompt
import shire.res.generated.resources.command_copy_name_full_account_data
import shire.res.generated.resources.command_copy_name_full_room_state
import shire.res.generated.resources.toast_added_to_space
import shire.res.generated.resources.toast_adding_to_space
import shire.res.generated.resources.toast_removed_from_space
import shire.res.generated.resources.toast_removing_from_space
import kotlin.collections.map
import kotlin.collections.orEmpty

private val GenericRoomActions = setOf(Action.Room.CopyRoomId)

// Rejecting an invite is leaving
private val RoomInviteActions = setOf(Action.Room.Join, Action.Room.Leave, Action.Room.MarkInviteSeen)
private val RoomNotJoinedActions = setOf(Action.Room.Join)

class RoomActionProvider(
    val sessionId: SessionId,
    val roomId: RoomId,
    val alias: RoomAlias? = null,
    val joinServerNames: List<String>? = null,
    val isInvite: Boolean,
    val isJoined: Boolean = !isInvite,
    val peekClient: suspend () -> MatrixClient?,
    val peekRoom: (suspend () -> BaseRoom?)?,
) : KeyboardActionProvider<Action.Room> {
    private val log = Logger.withTag("RoomActionProvider")

    override fun getPossibleActions() = if (isInvite)
        RoomInviteActions + GenericRoomActions
    else if (!isJoined)
        RoomNotJoinedActions + GenericRoomActions
    else
        Action.Room.entries.toSet() - RoomNotJoinedActions - Action.Room.MarkInviteSeen

    override fun ensureActionType(action: Action) = action as? Action.Room

    override fun handleNavigationModeEvent(
        context: ActionContext,
        key: KeyTrigger
    ): ActionResult {
        val keyConfig = context.keybindingConfig ?: return ActionResult.NoMatch
        return keyConfig.room.execute(context, key, ::handleAction)
    }

    override fun handleAction(
        context: ActionContext,
        action: Action.Room,
        args: List<String>
    ): ActionResult {
        return context.launchActionAsync(
            actionName = action.name,
            scope = GlobalActionsScope,
            context = Dispatchers.IO,
        ) {
            if (peekRoom == null) {
                val client = peekClient() ?: return@launchActionAsync ActionResult.Failure("Client not ready")
                val room = client.getJoinedRoom(roomId)
                    ?: client.getRoom(roomId)
                    ?: return@launchActionAsync handleActionWithoutRoom(context, action, args, client)
                room.use {
                    handleActionWithRoom(context, action, args, room, isPeekedRoom = false)
                }
            } else {
                val room = peekRoom() ?: run {
                    val client = peekClient() ?: return@launchActionAsync ActionResult.Failure("Client not ready")
                    return@launchActionAsync handleActionWithoutRoom(context, action, args, client)
                }
                handleActionWithRoom(context, action, args, room, isPeekedRoom = true)
            }
        }
    }

    private suspend fun handleActionWithRoom(
        context: ActionContext,
        action: Action.Room,
        args: List<String>,
        room: BaseRoom,
        isPeekedRoom: Boolean,
    ): ActionResult {
        return when (action) {
            Action.Room.MarkFavorite -> {
                val value = args.firstOrNull()?.toBooleanStrictOrNull() ?: true
                room.setIsFavorite(value).toActionResult()
            }
            Action.Room.MarkLowPriority -> {
                val value = args.firstOrNull()?.toBooleanStrictOrNull() ?: true
                room.setIsLowPriority(value).toActionResult()
            }
            Action.Room.ToggleIsFavorite -> {
                val value = !room.info().isFavorite
                room.setIsFavorite(value).toActionResult()
            }
            Action.Room.ToggleIsLowPriority -> {
                val value = !room.info().isLowPriority
                room.setIsLowPriority(value).toActionResult()
            }
            Action.Room.MarkRoomUnread -> {
                val value = args.firstOrNull()?.toBooleanStrictOrNull() ?: true
                room.setUnreadFlag(value).toActionResult()
            }
            Action.Room.MarkInviteSeen -> {
                val seenInvitesStore: SeenInvitesStore = UiState.appStateStore
                val value = args.firstOrNull()?.toBooleanStrictOrNull() ?: true
                val key = ScopedRoomKey(sessionId, roomId)
                if (value == seenInvitesStore.isInviteSeen(key)) {
                    ActionResult.Inapplicable
                } else {
                    if (value) {
                        seenInvitesStore.markInviteAsSeen(key)
                    } else {
                        seenInvitesStore.markInviteAsUnSeen(key)
                    }
                    ActionResult.Success()
                }
            }
            Action.Room.ClearUnreadFlag -> {
                room.setUnreadFlag(false).toActionResult()
            }
            Action.Room.MarkRoomRead -> {
                platformDismissNotification(sessionId, roomId)
                room.markAsRead(ReceiptType.READ).toActionResult()
            }
            Action.Room.MarkRoomReadPrivate -> {
                platformDismissNotification(sessionId, roomId)
                room.markAsRead(ReceiptType.READ_PRIVATE).toActionResult()
            }
            Action.Room.MarkRoomFullyRead -> {
                platformDismissNotification(sessionId, roomId)
                room.markAsRead(ReceiptType.FULLY_READ).toActionResult()
            }
            Action.Room.Join -> {
                // If we're not invited, may still have this room object from leaving earier.
                // Still need to use alias + via if possible in that case then.
                val isInvite = room.info().currentUserMembership == CurrentUserMembership.INVITED
                if (isInvite) {
                    room.joinTracked().toActionResult()
                } else {
                    peekClient()?.joinRoomByIdAndAliasTracked(
                        roomId = roomId,
                        roomIdOrAlias = alias?.toRoomIdOrAlias() ?: roomId.toRoomIdOrAlias(),
                        serverNames = joinServerNames.orEmpty(),
                    )?.toActionResult() ?: room.joinTracked().toActionResult()
                }
            }
            Action.Room.Leave -> {
                val info = room.info()
                val isInvite = info.currentUserMembership == CurrentUserMembership.INVITED
                context.withRoomActionConfirmation(
                    actionName = action.name,
                    room = room,
                    isPeekedRoom = isPeekedRoom,
                    prompt = if (isInvite) {
                        StringResourceHolder(Res.string.action_reject_room_invite_prompt)
                    } else {
                        info.name?.let {
                            StringResourceHolder(Res.string.action_leave_room_prompt, it.toStringHolder())
                        } ?: Res.string.action_leave_unnamed_room_prompt.toStringHolder()
                    },
                    confirmText = if (isInvite) {
                        Res.string.action_reject.toStringHolder()
                    } else {
                        Res.string.action_leave.toStringHolder()
                    },
                ) {
                    it.leaveTracked().toActionResult()
                }
            }
            Action.Room.KickUser -> {
                val joinedRoom = (room as? JoinedRoom) ?: return ActionResult.Inapplicable
                val userId = UserId(args.firstOrNull().orActionValidationError())
                val reason = args.getOrNull(1)
                val membership = joinedRoom.peekMember(userId)?.membership
                context.withRoomActionConfirmation(
                    actionName = action.name,
                    room = joinedRoom,
                    isPeekedRoom = isPeekedRoom,
                    prompt = when (membership) {
                        RoomMembershipState.INVITE -> Res.string.action_uninvite_user_prompt
                        RoomMembershipState.KNOCK -> Res.string.action_deny_knock_prompt
                        else -> Res.string.action_kick_user_prompt
                    }.toStringHolder(
                        joinedRoom.peekDisambiguatedDisplayName(userId).toStringHolder()
                    ),
                    confirmText = when (membership) {
                        RoomMembershipState.INVITE -> Res.string.action_uninvite
                        RoomMembershipState.KNOCK -> Res.string.action_deny_knock
                        else -> Res.string.action_kick
                    }.toStringHolder(),
                ) {
                    it.kickUser(userId, reason).toActionResult()
                }
            }
            Action.Room.InviteUser -> {
                val joinedRoom = (room as? JoinedRoom) ?: return ActionResult.Inapplicable
                val userId = UserId(args.firstOrNull().orActionValidationError())
                joinedRoom.inviteUserTracked(userId).toActionResult()
            }
            Action.Room.BanUser -> {
                val joinedRoom = (room as? JoinedRoom) ?: return ActionResult.Inapplicable
                val userId = UserId(args.firstOrNull().orActionValidationError())
                val reason = args.getOrNull(1)
                context.withRoomActionConfirmation(
                    actionName = action.name,
                    room = joinedRoom,
                    isPeekedRoom = isPeekedRoom,
                    prompt = Res.string.action_ban_user_prompt.toStringHolder(
                        joinedRoom.peekDisambiguatedDisplayName(userId).toStringHolder()
                    ),
                    confirmText = Res.string.action_ban.toStringHolder(),
                ) {
                    it.banUser(userId, reason).toActionResult()
                }
            }
            Action.Room.UnbanUser -> {
                val joinedRoom = (room as? JoinedRoom) ?: return ActionResult.Inapplicable
                val userId = UserId(args.firstOrNull().orActionValidationError())
                val reason = args.getOrNull(1)
                context.withRoomActionConfirmation(
                    actionName = action.name,
                    room = joinedRoom,
                    isPeekedRoom = isPeekedRoom,
                    prompt = Res.string.action_unban_user_prompt.toStringHolder(
                        joinedRoom.peekDisambiguatedDisplayName(userId).toStringHolder()
                    ),
                    confirmText = Res.string.action_unban.toStringHolder(),
                ) {
                    it.unbanUser(userId, reason).toActionResult()
                }
            }
            Action.Room.CopyRoomId -> {
                context.copyToClipboard(room.roomId.value)
            }
            Action.Room.CopyRoomMatrixToLink -> {
                room.getPermalink().mapActionResult {
                    context.copyToClipboard(it)
                }
            }
            Action.Room.CopyRoomMatrixLink -> {
                room.getMatrixPermalink().mapActionResult {
                    context.copyToClipboard(it)
                }
            }
            Action.Room.SetRoomUserDisplayName -> {
                val name = args.firstOrNull()
                room.setRoomUserDisplayName(name).toActionResult()
            }
            Action.Room.SetRoomUserAvatar -> {
                val avatar = args.firstOrNull()
                room.setRoomUserAvatarMxc(avatar).toActionResult()
            }
            Action.Room.SetRoomNotifications -> {
                val client = peekClient() ?: return ActionResult.Failure("Client not ready")
                val modeString = args.firstOrNull().orActionValidationError()
                val actionMode = ActionRoomNotificationSetting.tryResolve(modeString).orActionValidationError()
                val mode = actionMode.toNotificationMode()
                if (mode == null) {
                    client.notificationSettingsService.restoreDefaultRoomNotificationMode(room.roomId).toActionResult()
                } else {
                    client.notificationSettingsService.setRoomNotificationMode(room.roomId, mode).toActionResult()
                }
            }
            Action.Room.AddToSpace -> {
                val spaceId = args.firstOrNull()?.let { RoomId(it) }.orActionValidationError()
                val client = peekClient() ?: return ActionResult.Failure("Client not ready")
                val space = client.getRoom(spaceId) ?: return ActionResult.Failure("Space not found")
                space.use {
                    addRoomToSpace(context, space, room)
                }
            }
            Action.Room.RemoveFromSpace -> {
                val spaceId = args.firstOrNull()?.let { RoomId(it) }.orActionValidationError()
                val client = peekClient() ?: return ActionResult.Failure("Client not ready")
                val space = client.getRoom(spaceId) ?: return ActionResult.Failure("Space not found")
                space.use {
                    removeRoomFromSpace(context, space, room)
                }
            }
            Action.Room.ToggleRoomInSpace -> {
                val spaceId = args.firstOrNull()?.let { RoomId(it) }.orActionValidationError()
                val client = peekClient() ?: return ActionResult.Failure("Client not ready")
                val space = client.getRoom(spaceId) ?: return ActionResult.Failure("Space not found")
                space.use {
                    if (space.info().spaceChildren.any { it.roomId == room.roomId.value }) {
                        removeRoomFromSpace(context, space, room)
                    } else {
                        addRoomToSpace(context, space, room)
                    }
                }
            }
            Action.Room.SetRoomName -> {
                val joinedRoom = (room as? JoinedRoom) ?: return ActionResult.Inapplicable
                val name = args.firstOrNull() ?: ""
                joinedRoom.setName(name).toActionResult()
            }
            Action.Room.SetPrivateRoomName -> {
                val name = args.firstOrNull() ?: ""
                val client = peekClient() ?: return ActionResult.Failure("Client not ready")
                val content = if (name.isBlank()) {
                    "{}"
                } else {
                    Json.encodeToString(RoomNamePrivateContent(name))
                }
                client.setRoomAccountData(
                    roomId,
                    ROOM_ACCOUNT_DATA_PERSONAL_ROOM_NAME,
                    content,
                ).toActionResult()
            }
            Action.Room.SetRoomTopic -> {
                val joinedRoom = (room as? JoinedRoom) ?: return ActionResult.Inapplicable
                val topic = args.firstOrNull() ?: ""
                joinedRoom.setTopic(topic).toActionResult()
            }
            Action.Room.SetRoomAvatar -> {
                val joinedRoom = (room as? JoinedRoom) ?: return ActionResult.Inapplicable
                val avatarUrl = args.firstOrNull()
                if (avatarUrl == null) {
                    joinedRoom.removeAvatar().toActionResult()
                } else {
                    joinedRoom.setAvatarUrl(avatarUrl).toActionResult()
                }
            }
            Action.Room.CopyRoomState,
            Action.Room.ViewRoomState,
            Action.Room.CopyFullRoomState,
            Action.Room.ViewFullRoomState -> {
                val result = room.fetchFullRoomState()
                if (result.isSuccess) {
                    val joined = result.getOrNull()?.parseRoomStateSnapshot(log).formatEventContentDump(
                        eventType = { it.eventType },
                        content = {
                            when (action) {
                                Action.Room.CopyRoomState,
                                Action.Room.ViewRoomState -> it.content
                                Action.Room.CopyFullRoomState,
                                Action.Room.ViewFullRoomState -> it.raw
                            }
                        },
                        stateKey = { it.stateKey.ifEmpty { null } },
                    )
                    when (action) {
                        Action.Room.CopyRoomState,
                        Action.Room.CopyFullRoomState -> context.copyToClipboard(
                            joined,
                            Res.string.command_copy_name_full_room_state.toStringHolder(),
                        )
                        Action.Room.ViewRoomState,
                        Action.Room.ViewFullRoomState -> context.viewInExternalApp(joined, ".md")
                    }
                } else {
                    result.toActionResult()
                }
            }
            Action.Room.CopyFullRoomAccountData,
            Action.Room.ViewFullRoomAccountData -> {
                val client = peekClient() ?: return ActionResult.Failure("Client not ready")
                val result = client.getRoomAccountData(room.roomId)
                if (result.isSuccess) {
                    val joined = result.getOrNull().formatEventContentDump({ it.eventType }, { it.content.toPrettyJson() })
                    if (action == Action.Room.CopyFullRoomAccountData) {
                        context.copyToClipboard(
                            joined,
                            Res.string.command_copy_name_full_account_data.toStringHolder()
                        )
                    } else {
                        context.viewInExternalApp(joined, ".md")
                    }
                } else {
                    result.toActionResult()
                }
            }
            Action.Room.SetRoomAccountData -> {
                val eventType = args.firstOrNull().orActionValidationError()
                val content = args.getOrNull(1) ?: "{}"
                val client = peekClient() ?: return ActionResult.Failure("Client not ready")
                context.launchActionAsync(
                    "setRoomAccountData",
                    GlobalActionsScope,
                    Dispatchers.IO,
                    "setRoomAccountData/$roomId/$sessionId/$eventType",
                    notifyProcessing = true,
                ) {
                    client.setRoomAccountData(roomId, eventType, content).toActionResult()
                }
            }
            Action.Room.ConvertToDm -> {
                room.convertToDm()
            }
            Action.Room.ConvertToGroup -> {
                room.convertToGroup()
            }
            Action.Room.SetPowerLevel -> {
                if (room !is JoinedRoom) {
                    return ActionResult.Inapplicable
                }
                val userId = UserId(args.firstOrNull().orActionValidationError())
                val powerLevel = args.getOrNull(1)?.toLongOrNull().orActionValidationError()
                room.updateUsersRoles(
                    listOf(UserRoleChange(
                        userId,
                        RoomMember.Role.forPowerLevel(powerLevel),
                    ))
                ).toActionResult()
            }
            Action.Room.ReportRoom -> {
                val reason = args.firstOrNull()
                context.withRoomActionConfirmation(
                    actionName = "reportRoom/$roomId",
                    room = room,
                    isPeekedRoom = isPeekedRoom,
                    prompt = Res.string.action_report_room_prompt.toStringHolder(
                        (room.info().name ?: roomId.value).toStringHolder()
                    ),
                    confirmText = Res.string.action_report.toStringHolder(),
                ) {
                    it.reportRoom(reason).toActionResult(notifySuccess = true)
                }
            }
        }
    }

    private fun BaseRoom.peekMember(userId: UserId): RoomMember? =
        membersStateFlow.value.roomMembers()?.find { it.userId == userId }

    private fun BaseRoom.peekDisambiguatedDisplayName(userId: UserId): String =
        peekMember(userId)?.disambiguatedDisplayName ?: userId.value

    private suspend inline fun <reified T : BaseRoom> ActionContext.withRoomActionConfirmation(
        actionName: String,
        room: T,
        isPeekedRoom: Boolean,
        prompt: ComposableStringHolder,
        confirmText: ComposableStringHolder,
        crossinline block: suspend (T) -> ActionResult,
    ): ActionResult {
        return withCriticalActionConfirmationSuspend(
            prompt = prompt,
            confirmText = confirmText,
            scope = GlobalActionsScope,
            coroutineContext = Dispatchers.IO,
            actionName = actionName,
        ) {
            if (isPeekedRoom) {
                block(room)
            } else {
                // Needs a fresh room, old one already used up
                val client = peekClient()
                val freshRoom = if (T::class == JoinedRoom::class) {
                    client?.getJoinedRoom(roomId)
                } else {
                    client?.getRoom(roomId)
                }
                freshRoom?.use {
                    block(it as T)
                } ?: ActionResult.Failure("Room disappeared")
            }
        }
    }

    private suspend fun handleActionWithoutRoom(
        context: ActionContext,
        action: Action.Room,
        args: List<String>,
        client: MatrixClient,
    ): ActionResult {
        return when (action) {
            Action.Room.CopyRoomId -> {
                context.copyToClipboard(roomId.value)
            }
            Action.Room.Join -> {
                if (joinServerNames.isNullOrEmpty() && alias == null) {
                    client.joinRoomTracked(roomId).toActionResult()
                } else {
                    client.joinRoomByIdAndAliasTracked(
                        roomId,
                        alias?.toRoomIdOrAlias() ?: roomId.toRoomIdOrAlias(),
                        joinServerNames.orEmpty(),
                    ).toActionResult()
                }
            }
            else -> ActionResult.Failure("Room not ready")
        }
    }

    private suspend fun BaseRoom.convertToDm(): ActionResult {
        val members = getMembers()
        if (members.isFailure) {
            return members.toActionResult()
        }
        val dmContact = members.getOrNull()?.filter { it.userId != sessionId }?.takeIf { it.size == 1 }?.firstOrNull()
        if (dmContact == null) {
            return ActionResult.Failure("Found $dmContact DM member candidates")
        }
        return updateGlobalAccountData("m.direct") {
            it.orEmpty().toMutableMap().apply {
                this[dmContact.userId.value] = JsonArray(
                    (
                            this[dmContact.userId.value]?.jsonArray?.map { it.jsonPrimitive.content }.orEmpty()
                                    + roomId.value
                            ).map(::JsonPrimitive)
                )
            }.let(::JsonObject)
        }
    }

    private suspend fun BaseRoom.convertToGroup(): ActionResult {
        return updateGlobalAccountData("m.direct") {
            it?.toMutableMap()?.apply {
                this.forEach { (key, element) ->
                    if (element.jsonArray.any { it.jsonPrimitive.content == roomId.value }) {
                        this[key]?.jsonArray?.filter { it.jsonPrimitive.content != roomId.value }?.let { content ->
                            this[key] = JsonArray(content)
                        }
                    }
                }
            }?.let(::JsonObject)
        }
    }

    private suspend fun updateGlobalAccountData(eventType: String, update: (JsonObject?) -> JsonObject?): ActionResult {
        val client = peekClient() ?: return ActionResult.Failure("Client not ready")
        return client.updateAccountData(eventType, update)
    }

    private suspend fun addRoomToSpace(context: ActionContext, space: BaseRoom, room: BaseRoom): ActionResult {
        val spaceName = (space.info().name ?: space.roomId.value).toStringHolder()
        val roomName = (room.info().name ?: room.roomId.value).toStringHolder()
        return context.runWithMessage(
            messageId = "addRoomToSpace/${space.roomId}/${room.roomId}",
            start = StringResourceHolder(Res.string.toast_adding_to_space, roomName, spaceName),
            end = {
                if (it is ActionResult.Success) {
                    StringResourceHolder(Res.string.toast_added_to_space, roomName, spaceName)
                } else {
                    (it as? ActionResult.Failure)?.message?.toStringHolder()
                        ?: it.toString().toStringHolder()
                }
            }
        ) {
            space.addSpaceChild(room.roomId).toActionResult()
        }
    }

    private suspend fun removeRoomFromSpace(context: ActionContext, space: BaseRoom, room: BaseRoom): ActionResult {
        val spaceName = (space.info().name ?: space.roomId.value).toStringHolder()
        val roomName = (room.info().name ?: room.roomId.value).toStringHolder()
        return context.runWithMessage(
            messageId = "removeRoomFromSpace/${space.roomId}/${room.roomId}",
            start = StringResourceHolder(Res.string.toast_removing_from_space, roomName, spaceName),
            end = {
                if (it is ActionResult.Success) {
                    StringResourceHolder(Res.string.toast_removed_from_space, roomName, spaceName)
                } else {
                    (it as? ActionResult.Failure)?.message?.toStringHolder()
                        ?: it.toString().toStringHolder()
                }
            }
        ) {
            space.removeSpaceChild(room.roomId).toActionResult()
        }
    }

    override fun impliedArguments(): List<Pair<ActionArgumentPrimitive, String>> = listOf(
        ActionArgumentPrimitive.SessionId to sessionId.value,
        ActionArgumentPrimitive.RoomId to roomId.value,
    )
}

fun ActionRoomNotificationSetting.toNotificationMode(): RoomNotificationMode? {
    return when (this) {
        ActionRoomNotificationSetting.Default -> null
        ActionRoomNotificationSetting.All -> RoomNotificationMode.ALL_MESSAGES
        ActionRoomNotificationSetting.AllSilent -> RoomNotificationMode.ALL_MESSAGES_SILENT
        ActionRoomNotificationSetting.Mentions -> RoomNotificationMode.MENTIONS_AND_KEYWORDS_ONLY
        ActionRoomNotificationSetting.Mute -> RoomNotificationMode.MUTE
    }
}
