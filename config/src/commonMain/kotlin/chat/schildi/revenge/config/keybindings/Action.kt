package chat.schildi.revenge.config.keybindings

sealed interface Action {
    val name: String
    val aliases: kotlin.collections.List<String>
    val args: kotlin.collections.List<ActionArgument>
    enum class Global(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        Search,
        SearchUsers,
        Command,
        SetSetting(args = listOf(ActionArgumentPrimitive.SettingKey, OptionalSettingValue), aliases = listOf("set")),
        ResetSetting(args = listOf(ActionArgumentPrimitive.SettingKey), aliases = listOf("reset", "unset")),
        ToggleSetting(args = listOf(ActionArgumentPrimitive.SettingKey, OptionalSettingValue, OptionalSettingValue, OptionalSettingValue, OptionalSettingValue, OptionalSettingValue, OptionalSettingValue, OptionalSettingValue, OptionalSettingValue), aliases = listOf("toggle")),
        Exit(aliases = listOf("quit")),
        SetMinimized(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Boolean)), aliases = listOf("minimize")),
        ToggleMinimized,
        RecreateUi,
        RecreateWindow,
        ClearSessionCache(args = listOf(ActionArgumentPrimitive.SessionId)),
        CopyGlobalAccountData(args = listOf(ActionArgumentPrimitive.SessionId), aliases = listOf("copyAccountData", "copyGlobalAccountData")),
        ViewGlobalAccountData(args = listOf(ActionArgumentPrimitive.SessionId), aliases = listOf("viewAccountData", "viewGlobalAccountData")),
        SetGlobalAccountData(args = listOf(ActionArgumentPrimitive.SessionId, ActionArgumentPrimitive.AccountDataType, ActionArgumentOptional(ActionArgumentPrimitive.Json)), aliases = listOf("setAccountData")),
        CopyPushRules(args = listOf(ActionArgumentPrimitive.SessionId)),
        ViewPushRules(args = listOf(ActionArgumentPrimitive.SessionId)),
        VacuumDatabase(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.SessionId))),
        CreateRoom(args = listOf(ActionArgumentPrimitive.SessionId, ActionArgumentOptional(ActionArgumentPrimitive.RoomName)), aliases = listOf("createRoom")),
        CreateUnencryptedRoom(args = listOf(ActionArgumentPrimitive.SessionId, ActionArgumentOptional(ActionArgumentPrimitive.RoomName)), aliases = listOf("createUnencryptedRoom", "createRoomUnencrypted")),
        CreateDm(args = listOf(ActionArgumentPrimitive.SessionId, ActionArgumentPrimitive.UserId), aliases = listOf("createDm", "startDm")),
        CreateSpace(args = listOf(ActionArgumentPrimitive.SessionId, ActionArgumentOptional(ActionArgumentPrimitive.RoomName)), aliases = listOf("createSpace")),
        AutoSubscribeNotifiableRooms, // Experimental feature
        InspectFocusable(aliases = listOf("inspect")),
        Join(args = listOf(ActionArgumentPrimitive.SessionId, UnjoinedRoom, ViaServerVararg)),
        VerifyUser(args = listOf(ActionArgumentPrimitive.SessionId, ActionArgumentPrimitive.UserId)),
        ConsumeLink(args = listOf(ActionArgumentAnyOf(*DeepLink.arguments.toTypedArray(), *AttachmentUri.arguments.toTypedArray()))),
        OpenLink(args = listOf(ActionArgumentAnyOf(*DeepLink.arguments.toTypedArray(), ActionArgumentPrimitive.WebUrl))),
        EnableImagePack(args = listOf(ActionArgumentPrimitive.SessionId, RoomIdRelaxed, StateKey)),
        DisableImagePack(args = listOf(ActionArgumentPrimitive.SessionId, RoomIdRelaxed, StateKey)),
        IgnoreUser(aliases = listOf("blockUser"), args = listOf(ActionArgumentPrimitive.SessionId, ActionArgumentPrimitive.UserId)),
        UnignoreUser(aliases = listOf("unblockUser"), args = listOf(ActionArgumentPrimitive.SessionId, ActionArgumentPrimitive.UserId)),
        CopyIgnoredUsers(args = listOf(ActionArgumentPrimitive.SessionId)),
        // Alias is important here, it's what browsers will send us while assuming we speak HTTP
        HandleOAuthResponse(aliases = listOf("GET"), args = listOf(ActionArgumentPrimitive.OAuthCallbackPath, ActionArgumentRepeatable(ActionArgumentPrimitive.Ignored))),
        Logout(args = listOf(ActionArgumentPrimitive.SessionId)),
        LogoutOrDelete(args = listOf(ActionArgumentPrimitive.SessionId)),
        Crash,
        ReportBugWithLogs(aliases = listOf("SendBugReportWithLogs"), args = listOf(ActionArgumentPrimitive.BugDescription)),
        ForgetPushRegistrations,
        DiscardIncomingShare,
    }
    enum class AppMessage(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        ClearAppMessages,
        ConfirmActionAppMessage,
    }
    enum class Navigation(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        NavigateCurrent(aliases = listOf("navigate", "nav"), args = navigationArgs),
        NavigateAuto(args = navigationArgs),
        NavigateInNewWindow(aliases = listOf("open", "window"), args = navigationArgs),
        SplitHorizontal(aliases = listOf("split", "vsplit"), args = optionalNavigationArgs),
        SplitVertical(aliases = listOf("hsplit"), args = optionalNavigationArgs),
        CloseWindow(aliases = listOf("close")),
        CloseWindowUnlessLast,
        CloseDestination,
        CloseInnerDestination,
    }
    enum class NavigationItem(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        NavigateCurrent(aliases = listOf("navigate", "nav")),
        NavigateInNewWindow(aliases = listOf("open", "window")),
        NavigateAuto,
    }
    enum class CopyAble(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        CopyPlaintext(aliases = listOf("copy")),
        ViewPlaintext(aliases = listOf("viewPlaintext")),
        CopyUserId(aliases = listOf("copyUserId", "copyMXID")),
        CopyMxcUrl(aliases = listOf("copyMxc")),
        CopyFilePath(aliases = listOf("copyPath")),
    }
    enum class PlaintextEditAble(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        LaunchEdit(aliases = listOf("edit")),
        DiscardEdit(aliases = listOf("discard")),
        SaveEdit(aliases = listOf("save")),
    }
    enum class ImageEditAble(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        Set(aliases = listOf("setImage"), args = listOf(MxcOrAttachmentUri)),
        OpenPicker,
        OpenPickerAndSave,
        PasteFromClipboard,
        Clear(aliases = listOf("clearImage")),
        ClearAndSave,
        DiscardEdit(aliases = listOf("discardImage")),
        SaveEdit(aliases = listOf("saveImage")),
    }
    enum class OrderEditable(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList(),
    ) : Action {
        MoveUp(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Integer))),
        MoveDown(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Integer))),
    }
    enum class Focus(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        FocusUp,
        FocusDown,
        FocusLeft,
        FocusRight,
        FocusTop,
        FocusCenter,
        FocusBottom,
        FocusParent,
        FocusEnterContainer,
        FocusNextSplit,
        FocusVisibleListStart,
        FocusVisibleListEnd,
        FocusVisibleListTop,
        FocusVisibleListBottom,
        FocusByRole(args = listOf(ActionArgumentPrimitive.FocusRole)),
        OpenContextMenu,
    }
    enum class List(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        ScrollToTop,
        ScrollToBottom,
        ScrollToStart,
        ScrollToEnd,
        ScrollByDp(args = listOf(ActionArgumentPrimitive.DensityPixelsSigned)),
        ScrollByPage(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Factor))),
        AnimateScrollByDp(args = listOf(ActionArgumentPrimitive.DensityPixelsSigned)),
        AnimateScrollByPage(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Factor))),
    }
    enum class Split(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        Unsplit,
        UnsplitDestination(args = listOf(ActionArgumentPrimitive.DestinationName)),
        SwapSplit(aliases = listOf("swap")),
    }
    enum class Inbox(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        SetAccountHidden(args = listOf(SessionIdOrIndex, OptionalBoolean)),
        SetAccountSelected(args = listOf(SessionIdOrIndex, OptionalBoolean)),
        SetAccountExclusivelySelected(args = listOf(SessionIdOrIndex, OptionalBoolean)),
        SetAccountMuted(args = listOf(SessionIdOrIndex, OptionalBoolean)),
        ToggleAccountHidden(args = listOf(SessionIdOrIndex)),
        ToggleAccountSelected(args = listOf(SessionIdOrIndex)),
        ToggleAccountExclusivelySelected(args = listOf(SessionIdOrIndex)),
        ToggleAccountMuted(args = listOf(SessionIdOrIndex)),
        NavigateSpaceRelative(args = listOf(ActionArgumentPrimitive.Integer)),
        SelectSpace(args = listOf(SpaceIdSelectable)),
        SelectSpaceIfNotHidden(args = listOf(
            ActionArgumentAnyOf(
                ActionArgumentPrimitive.SpaceId,
                ActionArgumentPrimitive.PseudoSpaceId,
                ActionArgumentPrimitive.SpaceSelectionId,
            )
        )),
        SetSpaceExpanded(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Boolean))),
        ToggleSpaceExpanded,
        SearchPublicRooms(aliases = listOf("searchPublicRooms", "viewRoomDirectory")),
    }
    enum class Conversation(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        FocusComposer,
        HideComposerIfEmpty,
        ClearComposer,
        ComposeMessage,
        ComposeNotice,
        ComposeEmote(aliases = listOf("me")),
        ComposeSticker,
        ComposeCustomEvent(args = listOf(ActionArgumentPrimitive.EventType), aliases = listOf("sendEvent")),
        ComposeCustomStateEvent(args = listOf(ActionArgumentPrimitive.StateEventType, StateKey), aliases = listOf("sendState")),
        ComposerSend,
        ComposerInsertAtCursor(args = listOf(ActionArgumentPrimitive.Text)),
        ComposerCopySelection,
        ComposerPasteText,
        ComposerPasteAttachment,
        ComposerAddAttachment,
        ComposerSuggestionFocusNext,
        ComposerSuggestionFocusPrevious,
        ComposerSuggestionApplySelected,
        JumpToOwnReadReceipt,
        JumpToFullyRead,
        JumpToBottom,
        JumpToEventId(args = listOf(ActionArgumentPrimitive.EventId)),
        MarkTimelineRead,
        MarkTimelineReadPrivate,
        MarkTimelineFullyRead,
        InviteOrKickUser(aliases = listOf("kickOrInvite"), args = listOf(ActionArgumentPrimitive.UserId, OptionalReason)),
        CopyLoadedTimeline(aliases = listOf("copyTimeline", "copyLoadedMessages")),
        ViewLoadedTimeline(aliases = listOf("viewTimeline", "viewLoadedMessages")),
        CloseConversationBypassingReadTracking(aliases = listOf("closeUnread")),
        RevealAllMedia(aliases = listOf("revealAllMedia", "showAllMedia")),
        HideAllMedia(aliases = listOf("hideAllMedia")),
        ToggleRevealAllMedia(aliases = listOf("toggleRevealAllMedia", "toggleShowAllMedia")),
    }
    enum class Room(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        MarkFavorite(aliases = listOf("favorite", "SetIsFavorite"), args = listOf(OptionalBoolean)),
        MarkLowPriority(aliases = listOf("lowprio", "SetIsLowPriority"), args = listOf(OptionalBoolean)),
        ToggleIsFavorite,
        ToggleIsLowPriority,
        MarkRoomUnread(aliases = listOf("SetUnread", "MarkUnread"), args = listOf(OptionalBoolean)),
        MarkInviteSeen(args = listOf(OptionalBoolean)),
        ClearUnreadFlag,
        MarkRoomRead, // Different than timeline-based MarkRead
        MarkRoomReadPrivate, // Different than timeline-based MarkRead
        MarkRoomFullyRead, // Different than timeline-based MarkRead
        Join,
        Leave(aliases = listOf("part")),
        KickUser(aliases = listOf("kick"), args = listOf(ActionArgumentPrimitive.UserIdInRoom, OptionalReason)),
        InviteUser(aliases = listOf("invite"), args = listOf(ActionArgumentPrimitive.UserIdNotInRoom)),
        BanUser(aliases = listOf("ban"), args = listOf(ActionArgumentPrimitive.UserIdInRoom, OptionalReason)),
        UnbanUser(aliases = listOf("unban"), args = listOf(ActionArgumentPrimitive.UserIdNotInRoom, OptionalReason)),
        CopyRoomId,
        CopyRoomMatrixToLink(aliases = listOf("copyRoomMatrixToLink", "copyMatrixToRoomLink")),
        CopyRoomMatrixLink(aliases = listOf("copyRoomLink", "copyRoomMatrixLink", "copyMatrixRoomLink")),
        SetRoomUserDisplayName(aliases = listOf("myroomnick"), args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.UserName))),
        SetRoomUserAvatar(aliases = listOf("myroomavatar"), args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Mxc))),
        SetRoomNotifications(args = listOf(ActionArgumentPrimitive.RoomNotificationSetting)),
        AddToSpace(args = listOf(ActionArgumentPrimitive.NonParentSpaceId), aliases = listOf("assignToSpace")),
        RemoveFromSpace(args = listOf(ActionArgumentPrimitive.ParentSpaceId), aliases = listOf("unassignFromSpace")),
        ToggleRoomInSpace(args = listOf(ActionArgumentPrimitive.SpaceId)),
        SetRoomName(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.RoomName))),
        SetRoomTopic(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.RoomTopic))),
        SetRoomAvatar(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Mxc))),
        CopyRoomState(aliases = listOf("roomState", "copyRoomState")),
        ViewRoomState(aliases = listOf("viewRoomState")),
        CopyFullRoomState,
        ViewFullRoomState,
        CopyFullRoomAccountData(aliases = listOf("roomAccountData", "copyRoomAccountData")),
        ViewFullRoomAccountData(aliases = listOf("viewRoomAccountData")),
        SetRoomAccountData(args = listOf(ActionArgumentPrimitive.RoomAccountDataType, ActionArgumentOptional(ActionArgumentPrimitive.Json)), aliases = listOf("setRoomAccountData")),
        ConvertToDm,
        ConvertToGroup,
        SetPowerLevel(args = listOf(ActionArgumentPrimitive.UserIdInRoom, ActionArgumentPrimitive.PowerLevel)),
        SetPrivateRoomName(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.RoomName))),
        ReportRoom(args = listOf(OptionalReason)),
    }
    enum class Space(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        CopySortOrder(aliases = listOf("CopySpaceOrder")),
        SetSortOrder(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.SpaceOrder))),
        SetCatchAll(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Boolean))),
        SetCatchAllFilterMode(args = listOf(ActionArgumentPrimitive.SpaceCatchAllMode)),
        SetCatchAllInviteFilterMode(args = listOf(ActionArgumentPrimitive.SpaceCatchAllInviteMode)),
    }
    enum class Event(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        MarkEventRead,
        MarkEventReadPrivate,
        MarkEventFullyRead,
        ComposeEdit,
        ComposeReply,
        ComposeReaction,
        ForwardMessage(aliases = listOf("forward")),
        CopyContent,
        CopyFormattedBody,
        CopyEventSource,
        ViewEventSource(aliases = listOf("viewEventSource")),
        CopyEditedEventSource,
        ViewEditedEventSource(aliases = listOf("viewEditedEventSource")),
        CopyEventSourceContent,
        LoadEventSourceIntoComposer,
        CopyRawEventSource,
        ViewRawEventSource,
        CopyRedactedEventSource,
        ViewRedactedEventSource,
        CopyEventModel,
        ViewEventModel,
        CopyEventId,
        CopyMxc,
        CopyContentLink,
        OpenContentLinks,
        PromptOpenContentLink,
        CopyEventMatrixToLink(aliases = listOf("copyMessageMatrixToLink", "copyMatrixToEventLink", "copyMatrixToMessageLink")),
        CopyEventMatrixLink(aliases = listOf("copyMessageLink", "copyEventLink", "copyMessageMatrixLink", "copyEventMatrixLink", "copyMatrixEventLink", "copyMatrixMessageLink")),
        FollowMatrixLink(aliases = listOf("followMatrixLink", "followMatrixToLink"), args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.PositiveOffset))),
        Redact(aliases = listOf("rm", "del", "delete")),
        JumpToRepliedTo,
        JumpToRelatesTo,
        DownloadFile,
        DownloadFileAndOpen,
        ToggleReactionKey(args = listOf(ActionArgumentPrimitive.Text), aliases = listOf("react")),
        ToggleReactionIndex(args = listOf(ActionArgumentPrimitive.Index)),
        RetrySend,
        ExpandDetails(aliases = listOf("revealDetails", "expand", "revealSpoiler", "showSpoiler")),
        CollapseDetails(aliases = listOf("collapseDetails", "collapse", "hideSpoiler")),
        ToggleDetails(aliases = listOf("toggleDetails", "toggleSpoiler")),
        RevealMedia(aliases = listOf("revealMedia", "showMedia")),
        HideMedia(aliases = listOf("hideMedia")),
        ToggleMedia(aliases = listOf("toggleMedia")),
        Pin,
        Unpin,
        TogglePollVote(args = listOf(ActionArgumentPrimitive.PollAnswerId)),
        AddPollVote(args = listOf(ActionArgumentPrimitive.PollAnswerId)),
        RemovePollVote(args = listOf(ActionArgumentPrimitive.PollAnswerId)),
        TogglePollVoteByIndex(args = listOf(ActionArgumentPrimitive.Index), aliases = listOf("toggleVote")),
        AddPollVoteByIndex(args = listOf(ActionArgumentPrimitive.Index), aliases = listOf("vote")),
        RemovePollVoteByIndex(args = listOf(ActionArgumentPrimitive.Index), aliases = listOf("unvote")),
        PollEnd(args = listOf(ActionArgumentOptional(ActionArgumentPrimitive.Text)), aliases = listOf("endPoll")),
        ReportMessage(args = listOf(ActionArgumentPrimitive.Reason)),
        FocusEvent,
    }
    enum class User(
        override val aliases: kotlin.collections.List<String> = emptyList(),
        override val args: kotlin.collections.List<ActionArgument> = emptyList()
    ) : Action {
        CopyUserMatrixToLink(aliases = listOf("copyUserMatrixToLink", "copyMatrixToUserLink")),
        CopyUserMatrixLink(aliases = listOf("copyUserLink", "copyUserMatrixLink", "copyMatrixUserLink")),
    }
}

fun Action.handlesCommand(command: String): Boolean {
    val lowerCommand = command.lowercase()
    return lowerCommand == name.lowercase() || lowerCommand in aliases.map { it.lowercase() }
}

fun Action.minArgsSize() = args.count { it !is ActionArgumentOptional && it !is ActionArgumentRepeatable }
fun Action.maxArgsSize() = if (args.lastOrNull()?.consumesTrailingArgsWithSpace == true) Int.MAX_VALUE else args.size
