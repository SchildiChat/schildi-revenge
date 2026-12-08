package chat.schildi.revenge

import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.StringResourceHolder
import chat.schildi.revenge.config.keybindings.DestinationEnum
import com.beeper.android.messageformat.MatrixToLink
import io.element.android.libraries.matrix.api.core.EventId
import io.element.android.libraries.matrix.api.core.RoomAlias
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.room.CreateTimelineParams
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlinx.serialization.encoding.Decoder
import kotlinx.serialization.encoding.Encoder
import kotlinx.serialization.json.Json
import shire.res.generated.resources.Res
import shire.res.generated.resources.about
import shire.res.generated.resources.account_dev_tools_title
import shire.res.generated.resources.action_reorder_accounts
import shire.res.generated.resources.action_reorder_spaces
import shire.res.generated.resources.action_space_discovery
import shire.res.generated.resources.app_title_short
import shire.res.generated.resources.diagnostics
import shire.res.generated.resources.create_room
import shire.res.generated.resources.hint_settings
import shire.res.generated.resources.inbox
import shire.res.generated.resources.manage_accounts
import shire.res.generated.resources.message_reactions_title
import shire.res.generated.resources.message_read_receipts_title
import shire.res.generated.resources.push_history_title
import shire.res.generated.resources.room_dev_tools_title
import shire.res.generated.resources.room_details_title
import shire.res.generated.resources.select_account
import shire.res.generated.resources.threads_title
import shire.res.generated.resources.verification_request_title

val DEFAULT_WINDOW_APP_TITLE = StringResourceHolder(Res.string.app_title_short)

/**
 * Categories of destination for deciding on some navigation behavior (split-screen, new window, same destination)
 */
enum class DestinationCategory {
    INBOX,
    CONVERSATION,
    CONVERSATION_DETAILS,
    CONVERSATION_THREAD,
    SETTINGS,
    ABOUT,
    VERIFICATION,
    DEV_TOOLS,
    // Wildcard can be anything (wrapper or tmp loading destination resolving to sth else later)
    WILDCARD,
}

@Serializable
sealed interface Destination {
    // For referring to destinations via key bindings config.
    // Can't call `type` since that's reserved for interface serialization.
    val destinationId: DestinationEnum
    val category: DestinationCategory
    val title: ComposableStringHolder?

    // Data classes should contain everything we need to key on in the toString()
    fun key() = toString()

    sealed interface WithSession : Destination {
        val sessionId: SessionId
    }

    sealed interface WithRoomOptional : Destination, WithSession {
        val roomId: RoomId?
    }

    sealed interface WithRoom : Destination, WithRoomOptional {
        override val roomId: RoomId
    }

    @Serializable
    data object AccountManagement : Destination {
        override val destinationId = DestinationEnum.AccountManagement
        override val category = DestinationCategory.SETTINGS
        @Transient
        override val title = StringResourceHolder(Res.string.manage_accounts)
    }

    @Serializable
    data object Inbox : Destination {
        override val destinationId = DestinationEnum.Inbox
        override val category = DestinationCategory.INBOX
        override val title = StringResourceHolder(Res.string.inbox)
    }

    @Serializable
    data object Splash : Destination {
        override val destinationId = DestinationEnum.Splash
        override val category = DestinationCategory.WILDCARD
        override val title = DEFAULT_WINDOW_APP_TITLE
    }

    @Serializable
    data class Conversation(
        override val sessionId: SessionId,
        override val roomId: RoomId,
        val timelineParams: CreateTimelineParams? = null,
        // For joining new rooms, alias or via would be beneficial
        val alias: RoomAlias? = null,
        val joinServerNames: List<String>? = null,
        // CV screen handles room previews but for some room types, showing the timeline is not appropriate
        val allowRoomTypeBasedReNavigation: Boolean = false,
        val preferOpenAtUnread: Boolean? = null,
    ) : WithRoom {
        val preferDetailsPane = when (timelineParams) {
            null,
            is CreateTimelineParams.Focused -> false
            CreateTimelineParams.MediaOnly,
            is CreateTimelineParams.MediaOnlyFocused,
            CreateTimelineParams.PinnedOnly,
            is CreateTimelineParams.Threaded -> true
        }

        override val destinationId = if (preferDetailsPane)
            when (timelineParams) {
                CreateTimelineParams.PinnedOnly -> DestinationEnum.ConversationPins
                else -> DestinationEnum.ConversationThread
            }
        else
            DestinationEnum.Conversation

        override val category = if (preferDetailsPane)
            DestinationCategory.CONVERSATION_THREAD
        else
            DestinationCategory.CONVERSATION

        override val title = null
    }

    @Serializable
    data class CreateRoom(
        val initialSessionId: SessionId? = null,
    ) : Destination {
        override val destinationId = DestinationEnum.CreateRoom
        override val category = DestinationCategory.CONVERSATION
        @Transient
        override val title = StringResourceHolder(Res.string.create_room)
    }

    @Serializable
    data class RoomMembers(
        override val sessionId: SessionId,
        override val roomId: RoomId,
    ) : WithRoom {
        override val destinationId = DestinationEnum.RoomMembers
        override val category = DestinationCategory.CONVERSATION_DETAILS
        override val title = null
    }

    @Serializable
    data class RoomDetails(
        override val sessionId: SessionId,
        override val roomId: RoomId,
    ) : WithRoom {
        override val destinationId = DestinationEnum.RoomDetails
        override val category = DestinationCategory.CONVERSATION_DETAILS
        @Transient
        override val title = StringResourceHolder(Res.string.room_details_title)
    }

    @Serializable
    data class RoomThreads(
        override val sessionId: SessionId,
        override val roomId: RoomId,
    ) : WithRoom {
        override val destinationId = DestinationEnum.RoomThreads
        override val category = DestinationCategory.CONVERSATION_DETAILS
        @Transient
        override val title = StringResourceHolder(Res.string.threads_title)
    }

    @Serializable
    data class MessageReactions(
        override val sessionId: SessionId,
        override val roomId: RoomId,
        val eventId: EventId,
    ) : WithRoom {
        override val destinationId = DestinationEnum.MessageReactions
        override val category = DestinationCategory.CONVERSATION_DETAILS
        @Transient
        override val title = StringResourceHolder(Res.string.message_reactions_title)
    }

    @Serializable
    data class MessageReadReceipts(
        override val sessionId: SessionId,
        override val roomId: RoomId,
        val eventId: EventId,
    ) : WithRoom {
        override val destinationId = DestinationEnum.MessageReadReceipts
        override val category = DestinationCategory.CONVERSATION_DETAILS
        @Transient
        override val title = StringResourceHolder(Res.string.message_read_receipts_title)
    }

    @Serializable
    data class UserDetails(
        override val sessionId: SessionId,
        val userId: UserId,
        override val roomId: RoomId?,
    ) : WithRoomOptional {
        override val destinationId = DestinationEnum.UserDetails
        override val category = DestinationCategory.CONVERSATION_DETAILS
        override val title = null
    }

    @Serializable
    data class SpaceDiscovery(
        override val sessionId: SessionId,
        override val roomId: RoomId,
    ) : WithRoom {
        override val destinationId = DestinationEnum.SpaceDiscovery
        override val category = DestinationCategory.CONVERSATION
        @Transient
        override val title = StringResourceHolder(Res.string.action_space_discovery)
    }

    @Serializable
    data class Settings(
        @Serializable(with = DestinationStateHolderSerializer::class)
        val root: DestinationStateHolder = DestinationStateHolder.forInitialDestination(SettingsPane()),
        @Serializable(with = DestinationStateHolderSerializer::class)
        val details: DestinationStateHolder = DestinationStateHolder.forInitialDestination(
            MultiPaneSettingsPlaceholder,
        ),
    ) : Destination, MultiPane {
        override val destinationId = DestinationEnum.Settings
        override val category = DestinationCategory.SETTINGS
        @Transient
        override val title = StringResourceHolder(Res.string.hint_settings)
        override fun accessDestinationStateHolders() = listOf(root, details)
        override fun closeWrappedDestination(holder: DestinationStateHolder) =
            details.replaceWithPlaceholder(MultiPaneSettingsPlaceholder)
    }

    @Serializable
    data class SettingsPane(
        val rootPreferenceCategory: String? = null,
    ) : Destination {
        override val destinationId = if (rootPreferenceCategory == null)
            DestinationEnum.SettingsRoot
        else
            DestinationEnum.SettingsDetails
        override val category = DestinationCategory.SETTINGS
        @Transient
        override val title = StringResourceHolder(Res.string.hint_settings)
    }

    @Serializable
    data object About : Destination {
        override val destinationId = DestinationEnum.About
        override val category = DestinationCategory.ABOUT
        override val title = StringResourceHolder(Res.string.about)
    }

    @Serializable
    data object Diagnostics : Destination {
        override val destinationId = DestinationEnum.Diagnostics
        override val category = DestinationCategory.SETTINGS
        override val title = StringResourceHolder(Res.string.diagnostics)
    }

    @Serializable
    data class VerificationRequest(
        override val sessionId: SessionId,
    ) : WithSession {
        override val destinationId = DestinationEnum.VerificationRequest
        override val category = DestinationCategory.VERIFICATION
        @Transient
        override val title = StringResourceHolder(Res.string.verification_request_title)

        override fun key() = "VerificationRequest($sessionId)"
    }

    @Serializable
    data class SessionSelector(
        val selectionType: SessionSelectorType,
    ) : Destination {
        @Serializable
        sealed interface SessionSelectorType {
            suspend fun buildDestination(sessionId: SessionId): Result<Destination>
            @Serializable
            data class MatrixLink(
                val link: MatrixToLink,
            ) : SessionSelectorType {
                override suspend fun buildDestination(sessionId: SessionId): Result<Destination> {
                    return when (link) {
                        is MatrixToLink.MessageLink -> link.toDestination(sessionId)
                        is MatrixToLink.RoomLink -> link.toDestination(sessionId)
                        is MatrixToLink.UserMention -> Result.success(link.toDestination(sessionId, null))
                    }
                }
            }
        }
        override val destinationId = DestinationEnum.SessionSelector
        override val category = DestinationCategory.WILDCARD
        @Transient
        override val title = StringResourceHolder(Res.string.select_account)
        suspend fun build(sessionId: SessionId) = selectionType.buildDestination(sessionId)
    }

    @Serializable
    data object OrderAccounts : Destination {
        override val destinationId = DestinationEnum.OrderAccounts
        override val category = DestinationCategory.SETTINGS
        override val title = StringResourceHolder(Res.string.action_reorder_accounts)
    }

    @Serializable
    data object OrderTopLevelSpaces : Destination {
        override val destinationId = DestinationEnum.OrderTopLevelSpaces
        override val category = DestinationCategory.SETTINGS
        override val title = StringResourceHolder(Res.string.action_reorder_spaces)
    }

    @Serializable
    data class OrderSpaceChildren(
        override val sessionId: SessionId,
        override val roomId: RoomId,
    ) : WithRoom {
        override val destinationId = DestinationEnum.OrderSpaceChildren
        override val category = DestinationCategory.SETTINGS
        @Transient
        override val title = StringResourceHolder(Res.string.action_reorder_spaces)
    }

    @Serializable
    data class AccountDevTools(
        override val sessionId: SessionId,
    ) : WithSession {
        override val destinationId = DestinationEnum.AccountDevTools
        override val category = DestinationCategory.DEV_TOOLS
        @Transient
        override val title = StringResourceHolder(Res.string.account_dev_tools_title)
    }

    @Serializable
    data class RoomDevTools(
        override val sessionId: SessionId,
        override val roomId: RoomId,
    ) : WithRoom {
        override val destinationId = DestinationEnum.RoomDevTools
        override val category = DestinationCategory.DEV_TOOLS
        @Transient
        override val title = StringResourceHolder(Res.string.room_dev_tools_title)
    }

    @Serializable
    data class PushHistory(
        val sessionId: SessionId? = null,
    ) : Destination {
        override val destinationId = DestinationEnum.PushHistory
        override val category = DestinationCategory.DEV_TOOLS
        @Transient
        override val title = StringResourceHolder(Res.string.push_history_title)
    }

    sealed interface WrappingDestination : Destination {
        fun accessDestinationStateHolders(): List<DestinationStateHolder>
        fun closeWrappedDestination(holder: DestinationStateHolder): Boolean
    }

    sealed interface Split : WrappingDestination {
        val primary: DestinationStateHolder
        val secondary: DestinationStateHolder
        override fun accessDestinationStateHolders() = listOf(primary, secondary)
        override fun closeWrappedDestination(holder: DestinationStateHolder): Boolean {
            holder.replaceWith(primary.state.value)
            return true
        }
    }

    @Serializable
    data class SplitHorizontal(
        @Serializable(with = DestinationStateHolderSerializer::class)
        override val primary: DestinationStateHolder,
        @Serializable(with = DestinationStateHolderSerializer::class)
        override val secondary: DestinationStateHolder,
    ) : Split {
        override val destinationId = DestinationEnum.SplitHorizontal
        override val category = DestinationCategory.WILDCARD
        override val title = null
    }

    @Serializable
    data class SplitVertical(
        @Serializable(with = DestinationStateHolderSerializer::class)
        override val primary: DestinationStateHolder,
        @Serializable(with = DestinationStateHolderSerializer::class)
        override val secondary: DestinationStateHolder,
    ) : Split {
        override val destinationId = DestinationEnum.SplitVertical
        override val category = DestinationCategory.WILDCARD
        override val title = null
    }

    sealed interface MultiPane : WrappingDestination
    sealed interface MultiPanePlaceholder : Destination

    @Serializable
    data object MultiPaneSettingsPlaceholder : MultiPanePlaceholder {
        override val destinationId: DestinationEnum = DestinationEnum.SplitSettingsDetailsPlaceholder
        override val category: DestinationCategory = DestinationCategory.SETTINGS
        override val title = null
    }

    @Serializable
    data object MultiPaneConversationPlaceholder : MultiPanePlaceholder {
        override val destinationId: DestinationEnum = DestinationEnum.SplitConversationPlaceholder
        override val category: DestinationCategory = DestinationCategory.CONVERSATION
        override val title = null
    }

    @Serializable
    data object MultiPaneRoomInfoPlaceholder : MultiPanePlaceholder {
        override val destinationId: DestinationEnum = DestinationEnum.SplitRoomDetailsPlaceholder
        override val category: DestinationCategory = DestinationCategory.CONVERSATION_DETAILS
        override val title = null
    }

    @Serializable
    data class InboxConversationMultiPane(
        @Serializable(with = DestinationStateHolderSerializer::class)
        val inbox: DestinationStateHolder = DestinationStateHolder.forInitialDestination(Inbox),
        @Serializable(with = DestinationStateHolderSerializer::class)
        val conversation: DestinationStateHolder = DestinationStateHolder.forInitialDestination(
            MultiPaneConversationPlaceholder,
        ),
    ) : MultiPane {
        override val destinationId = DestinationEnum.InboxConversationSplit
        override val category = DestinationCategory.INBOX
        override val title = null
        override fun accessDestinationStateHolders() = listOf(inbox, conversation)
        override fun closeWrappedDestination(holder: DestinationStateHolder) =
            conversation.replaceWithPlaceholder(MultiPaneConversationPlaceholder)
    }

    @Serializable
    data class ConversationDetailsMultiPane(
        @Serializable(with = DestinationStateHolderSerializer::class)
        val conversation: DestinationStateHolder,
        @Serializable(with = DestinationStateHolderSerializer::class)
        val details: DestinationStateHolder = DestinationStateHolder.forInitialDestination(
            MultiPaneRoomInfoPlaceholder,
        ),
    ) : MultiPane {
        constructor(conversationDestination: Conversation) : this(
            conversation = DestinationStateHolder.forInitialDestination(conversationDestination),
        )

        override val destinationId = DestinationEnum.ConversationDetailsSplit
        override val category = DestinationCategory.CONVERSATION
        override val title = null
        override fun accessDestinationStateHolders() = listOf(conversation, details)
        override fun closeWrappedDestination(holder: DestinationStateHolder) =
            details.replaceWithPlaceholder(MultiPaneRoomInfoPlaceholder)
    }

    @Serializable
    data class SpaceDiscoveryDetailsMultiPane(
        @Serializable(with = DestinationStateHolderSerializer::class)
        val spaceDiscovery: DestinationStateHolder,
        @Serializable(with = DestinationStateHolderSerializer::class)
        val details: DestinationStateHolder = DestinationStateHolder.forInitialDestination(
            MultiPaneRoomInfoPlaceholder,
        ),
    ) : MultiPane {
        constructor(spaceDiscoveryDestination: SpaceDiscovery) : this(
            spaceDiscovery = DestinationStateHolder.forInitialDestination(spaceDiscoveryDestination),
        )

        override val destinationId = DestinationEnum.SpaceDiscoveryDetailsSplit
        override val category = DestinationCategory.CONVERSATION
        override val title = null
        override fun accessDestinationStateHolders() = listOf(spaceDiscovery, details)
        override fun closeWrappedDestination(holder: DestinationStateHolder) =
            details.replaceWithPlaceholder(MultiPaneRoomInfoPlaceholder)
    }

    companion object {
        fun deserializedFromString(destination: String) = runCatching {
            Json.decodeFromString<Destination>(destination)
        }
    }
}

private fun DestinationStateHolder.replaceWithPlaceholder(placeholder: Destination.MultiPanePlaceholder): Boolean {
    if (state.value.destination is Destination.MultiPanePlaceholder) return false
    navigate(placeholder, NavigationPreference.REPLACE)
    return true
}

fun Destination.serializedToString() = Json.encodeToString(this)

/**
 * Serializing a DestinationStateHolder just snapshots the current destination state.
 * Deserializing furthermore drops all state except the last destination.
 */
object DestinationStateHolderSerializer : KSerializer<DestinationStateHolder> {
    override val descriptor = DestinationState.serializer().descriptor
    override fun serialize(
        encoder: Encoder,
        value: DestinationStateHolder
    ) {
        encoder.encodeSerializableValue(DestinationState.serializer(), value.state.value)
    }

    override fun deserialize(decoder: Decoder): DestinationStateHolder {
        return DestinationStateHolder.forInitialDestination(
            decoder.decodeSerializableValue(DestinationState.serializer()).destination,
        )
    }
}
