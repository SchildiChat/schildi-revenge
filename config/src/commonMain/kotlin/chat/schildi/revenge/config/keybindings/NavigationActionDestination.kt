package chat.schildi.revenge.config.keybindings

enum class DestinationEnum(
    val destName: String,
    val aliases: List<String> = emptyList(),
) {
    Splash("Splash"),
    AccountManagement("AccountManagement", listOf("accounts", "accountmanagement")),
    Inbox("Inbox", listOf("inbox")),
    Conversation("Conversation", listOf("room", "conversation", "chat")),
    CreateRoom("CreateRoom", listOf("createRoom")),
    ConversationThread("ConversationThread", listOf("thread")),
    ConversationPins("ConversationPins", listOf("pinnedMessages")),
    ConversationOpenedAtBottom("ConversationOpenedAtBottom"), // Alias to Conversation but bypass open-at-unread setting
    RoomDetails("RoomDetails", listOf("roomDetails", "roomInfo")),
    RoomMembers("RoomMembers", listOf("members")),
    RoomThreads("RoomThreads", listOf("threads")),
    MessageReactions("MessageReactions", listOf("reactions")),
    MessageReadReceipts("MessageReadReceipts", listOf("readReceipts", "receipts")),
    UserDetails("UserDetails", listOf("user")),
    SpaceDiscovery("SpaceDiscovery", listOf("space")),
    Settings("Settings", listOf("settings")),
    SettingsRoot("SettingsRoot"),
    SettingsDetails("SettingsDetails"),
    Diagnostics("Diagnostics", listOf("diagnostics")),
    About("About", listOf("about")),
    VerificationRequest("VerificationRequest"),
    SessionSelector("SessionSelector"),
    OrderAccounts("OrderAccounts", listOf("orderAccounts")),
    OrderTopLevelSpaces("OrderTopLevelSpaces", listOf("orderTopLevelSpaces")),
    OrderSpaceChildren("OrderSpaceChildren", listOf("orderSpaceChildren")),
    AccountDevTools("AccountDevTools", listOf("accountDevTools")),
    RoomDevTools("RoomDevTools", listOf("roomDevTools")),
    PushHistory("PushHistory", listOf("pushHistory")),
    SplitHorizontal("SplitHorizontal"),
    SplitVertical("SplitVertical"),
    SplitConversationPlaceholder("SplitConversationPlaceholder"),
    SplitRoomDetailsPlaceholder("SplitRoomDetailsPlaceholder"),
    SplitSettingsDetailsPlaceholder("SplitSettingsDetailsPlaceholder"),
    InboxConversationSplit("InboxConversationSplit", listOf("home")),
    ConversationDetailsSplit("ConversationDetailsSplit", listOf("chatDetails", "conversationDetails")),
    SpaceDiscoveryDetailsSplit("SpaceDiscoveryDetailsSplit", listOf("spaceDetails"));

    fun allDestinationNames() = aliases + destName
    fun matches(destinationName: String): Boolean {
        val destinationCheck = destinationName.lowercase()
        return allDestinationNames().any { it.lowercase() == destinationCheck }
    }
}

val SUGGESTED_DESTINATION_STRINGS = listOf(
    DestinationEnum.Inbox.aliases[0],
    DestinationEnum.AccountManagement.aliases[0],
    DestinationEnum.Conversation.aliases[0],
    DestinationEnum.CreateRoom.aliases[0],
    DestinationEnum.ConversationPins.aliases[0],
    DestinationEnum.About.aliases[0],
    DestinationEnum.Diagnostics.aliases[0],
    DestinationEnum.Settings.aliases[0],
    DestinationEnum.AccountDevTools.aliases[0],
    DestinationEnum.RoomDevTools.aliases[0],
    DestinationEnum.InboxConversationSplit.aliases[0],
    DestinationEnum.ConversationDetailsSplit.aliases[0],
    DestinationEnum.RoomDetails.aliases[0],
    DestinationEnum.OrderAccounts.aliases[0],
    DestinationEnum.OrderTopLevelSpaces.aliases[0],
    DestinationEnum.OrderSpaceChildren.aliases[0],
)

val ALLOWED_DESTINATION_STRINGS = listOf(
    DestinationEnum.Inbox.allDestinationNames(),
    DestinationEnum.AccountManagement.allDestinationNames(),
    DestinationEnum.Conversation.allDestinationNames(),
    DestinationEnum.ConversationOpenedAtBottom.allDestinationNames(),
    DestinationEnum.CreateRoom.allDestinationNames(),
    DestinationEnum.ConversationPins.allDestinationNames(),
    DestinationEnum.About.allDestinationNames(),
    DestinationEnum.Diagnostics.allDestinationNames(),
    DestinationEnum.Settings.allDestinationNames(),
    DestinationEnum.RoomDetails.allDestinationNames(),
    DestinationEnum.RoomMembers.allDestinationNames(),
    DestinationEnum.RoomThreads.allDestinationNames(),
    DestinationEnum.MessageReactions.allDestinationNames(),
    DestinationEnum.MessageReadReceipts.allDestinationNames(),
    DestinationEnum.UserDetails.allDestinationNames(),
    DestinationEnum.SpaceDiscovery.allDestinationNames(),
    DestinationEnum.OrderAccounts.allDestinationNames(),
    DestinationEnum.OrderTopLevelSpaces.allDestinationNames(),
    DestinationEnum.OrderSpaceChildren.allDestinationNames(),
    DestinationEnum.AccountDevTools.allDestinationNames(),
    DestinationEnum.RoomDevTools.allDestinationNames(),
    DestinationEnum.PushHistory.allDestinationNames(),
    //DestinationEnum.VerificationRequest.allDestinationNames(), // Sometimes useful for testing, but most of the time not
    DestinationEnum.InboxConversationSplit.allDestinationNames(),
    DestinationEnum.ConversationDetailsSplit.allDestinationNames(),
    DestinationEnum.SpaceDiscoveryDetailsSplit.allDestinationNames(),
).flatten()

fun String.destinationRequiresSessionId() = this in listOf("chat", "conversation", "room", "roomDetails", "members", "threads", "reactions", "user", "chatDetails", "conversationDetails", "accountDevTools", "roomDevTools", "pushHistory", "spaceDiscovery", "spaceDetails", "verificationRequest", "orderSpaceChildren")
fun String.destinationRequiresResolvableRoom() = this in listOf("chat", "conversation", "room", "roomDetails", "members", "threads", "reactions", "chatDetails", "conversationDetails", "roomDevTools", "spaceDiscovery", "spaceDetails", "orderSpaceChildren")
fun String.destinationRequiresUserId() = this in listOf("user")
fun String.destinationRequiresEventId() = this in listOf("reactions")

data object NavigationDestinationSessionId : ActionArgumentContextBased {
    override val name: String = "NavigationDestinationSessionId"
    override val consumesTrailingArgsWithSpace = false
    override fun canHold(primitive: ActionArgumentPrimitive) = primitive == ActionArgumentPrimitive.SessionId
    override fun getFor(context: CommandArgContext): ActionArgument {
        val destinations = context.findAll(ActionArgumentPrimitive.NavigatableDestination)
        val enabled = destinations.any { it.destinationRequiresSessionId() }
        return if (enabled) {
            ActionArgumentPrimitive.SessionId
        } else {
            ActionArgumentPrimitive.Empty
        }
    }
}

data object NavigationDestinationRoomOrUser : ActionArgumentContextBased {
    override val name: String = "NavigationDestinationRoomOrUser"
    override val consumesTrailingArgsWithSpace = false
    override fun canHold(primitive: ActionArgumentPrimitive) = primitive == ActionArgumentPrimitive.RoomId ||
            primitive == ActionArgumentPrimitive.ExistingDmUserId ||
            primitive == ActionArgumentPrimitive.UserId ||
            primitive == ActionArgumentPrimitive.SessionId
    override fun getFor(context: CommandArgContext): ActionArgument {
        val destinations = context.findAll(ActionArgumentPrimitive.NavigatableDestination)
        return when {
            destinations.any { it.destinationRequiresResolvableRoom() } -> ResolvableRoom
            destinations.any { it.destinationRequiresUserId() } -> ActionArgumentPrimitive.UserId
            else -> ActionArgumentPrimitive.Empty
        }
    }
}

data object NavigationDestinationEventId : ActionArgumentContextBased {
    override val name: String = "NavigationDestinationEventId"
    override val consumesTrailingArgsWithSpace = false
    override fun canHold(primitive: ActionArgumentPrimitive) = primitive == ActionArgumentPrimitive.EventId
    override fun getFor(context: CommandArgContext): ActionArgument {
        val destinations = context.findAll(ActionArgumentPrimitive.NavigatableDestination)
        val enabled = destinations.any { it.destinationRequiresEventId() }
        return if (enabled) {
            ActionArgumentPrimitive.EventId
        } else {
            ActionArgumentPrimitive.Empty
        }
    }
}
