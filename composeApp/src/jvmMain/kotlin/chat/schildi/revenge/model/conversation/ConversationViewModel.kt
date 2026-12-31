package chat.schildi.revenge.model.conversation

import androidx.compose.foundation.text.input.insert
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextRange
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import chat.schildi.lib.preferences.ComposerFormat
import chat.schildi.lib.preferences.ScPref
import chat.schildi.lib.preferences.ScPreferencesStore
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.lib.preferences.safeLookup
import chat.schildi.lib.preferences.toComposerFormatOrDefault
import chat.schildi.matrixsdk.RoomFeaturesEvent
import chat.schildi.matrixsdk.ScTimelineFilterSettings
import chat.schildi.matrixsdk.urlpreview.UrlPreviewProvider
import chat.schildi.matrixsdk.urlpreview.UrlPreviewStateProvider
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.StringResourceHolder
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.GlobalActionsScope
import chat.schildi.revenge.MessageFormatDefaults
import chat.schildi.revenge.PrettyJson
import chat.schildi.revenge.TitleProvider
import chat.schildi.revenge.UiState
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.AppMessage
import chat.schildi.revenge.actions.ConfirmActionAppMessage
import chat.schildi.revenge.actions.FlatMergedKeyboardActionProvider
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.KeyboardActionProvider
import chat.schildi.revenge.actions.RoomContextSuggestionsProvider
import chat.schildi.revenge.actions.UserIdSuggestion
import chat.schildi.revenge.actions.UserIdSuggestionsProvider
import chat.schildi.revenge.actions.execute
import chat.schildi.revenge.actions.ClipboardAttachment
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.actions.hasClipboardAttachment
import chat.schildi.revenge.actions.launchActionAsync
import chat.schildi.revenge.actions.mapActionResult
import chat.schildi.revenge.actions.orActionInapplicable
import chat.schildi.revenge.actions.orActionValidationError
import chat.schildi.revenge.actions.platformGetClipboardEntry
import chat.schildi.revenge.actions.platformHasUserFacingFilePaths
import chat.schildi.revenge.actions.platformOpenFile
import chat.schildi.revenge.actions.platformPersistDownload
import chat.schildi.revenge.actions.readClipboardAttachment
import chat.schildi.revenge.actions.readClipboardFiles
import chat.schildi.revenge.actions.readClipboardHtml
import chat.schildi.revenge.actions.readClipboardText
import chat.schildi.revenge.actions.toActionResult
import chat.schildi.revenge.compose.components.ContextMenuActionEntry
import chat.schildi.revenge.compose.components.KeyboardShortcutHighlightStrategy
import chat.schildi.revenge.compose.components.keyboardShortcutFromIndex
import chat.schildi.revenge.compose.destination.conversation.virtual.TimelineItemDebugLineInstance
import chat.schildi.revenge.compose.search.SearchProvider
import chat.schildi.revenge.compose.util.insertAtCursor
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.config.keybindings.ActionArgumentPrimitive
import chat.schildi.revenge.config.keybindings.KeyTrigger
import chat.schildi.revenge.media.MediaDownloadRepo
import chat.schildi.revenge.model.Attachment
import chat.schildi.revenge.model.CheckpointLoadState
import chat.schildi.revenge.model.ComposerEmojiSuggestion
import chat.schildi.revenge.model.ComposerRoomInfo
import chat.schildi.revenge.model.ComposerState
import chat.schildi.revenge.model.ComposerSuggestion
import chat.schildi.revenge.model.ComposerSuggestionsProvider
import chat.schildi.revenge.model.ComposerSuggestionsState
import chat.schildi.revenge.model.ComposerViewModel
import chat.schildi.revenge.model.DraftAttachmentSource
import chat.schildi.revenge.model.DraftAuxState
import chat.schildi.revenge.model.DraftKey
import chat.schildi.revenge.model.DraftRepo
import chat.schildi.revenge.model.DraftStateWrapper
import chat.schildi.revenge.model.DraftType
import chat.schildi.revenge.model.DraftValue
import chat.schildi.revenge.model.ImagePackProvider
import chat.schildi.revenge.model.IncomingShare
import chat.schildi.revenge.model.LoadCheckPoint
import chat.schildi.revenge.model.LoadStateHolder
import chat.schildi.revenge.model.MutualRoomsProvider
import chat.schildi.revenge.model.PendingAction
import chat.schildi.revenge.model.PendingActionState
import chat.schildi.revenge.model.PendingGlobalActions
import chat.schildi.revenge.model.PendingShare
import chat.schildi.revenge.model.RevengeRoomListDataSource
import chat.schildi.revenge.model.RoomActionProvider
import chat.schildi.revenge.model.roomMemberPermissionsFlow
import chat.schildi.revenge.model.RoomFeatures.allowRoomMentions
import chat.schildi.revenge.model.RoomFeatures.toSupportedMarkdownFeatures
import chat.schildi.revenge.model.SharedFile
import chat.schildi.revenge.model.ShowMediaPolicy
import chat.schildi.revenge.model.UserActionProvider
import chat.schildi.revenge.model.asCheckpointLoadedOrPending
import chat.schildi.revenge.model.buildAttachmentForFile
import chat.schildi.revenge.model.buildRemoteAttachmentForMessage
import chat.schildi.revenge.model.canSendEmpty
import chat.schildi.revenge.model.fileOrNull
import chat.schildi.revenge.model.getCurrentCompletionEntity
import chat.schildi.revenge.model.intentionalMentions
import chat.schildi.revenge.model.isForwardable
import chat.schildi.revenge.model.platformOnMessageSent
import chat.schildi.revenge.model.sendsNewTimelineMessage
import chat.schildi.revenge.model.shouldApplyMediaPolicy
import chat.schildi.revenge.model.shouldSendTypingIndicator
import chat.schildi.revenge.model.toFormattedDraft
import chat.schildi.revenge.model.toSdkImageInfo
import chat.schildi.revenge.notification.platformAutoDismissNotification
import chat.schildi.revenge.notification.platformDismissNotification
import chat.schildi.revenge.plaintext.EventTextFormat
import chat.schildi.revenge.plaintext.limit
import chat.schildi.revenge.preferences.RevengePrefs
import chat.schildi.revenge.toDestination
import chat.schildi.revenge.toPrettyJson
import chat.schildi.revenge.util.ScJson
import chat.schildi.revenge.util.combine
import chat.schildi.revenge.util.filepicker.FilePicker
import chat.schildi.revenge.util.flowClosable
import chat.schildi.revenge.util.tryOrNull
import co.touchlab.kermit.Logger
import com.beeper.android.messageformat.MatrixFormatInteractionState
import com.beeper.android.messageformat.MatrixToLink
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState
import com.beeper.android.messageformat.composer.composerClipEntry
import com.beeper.android.messageformat.composer.messageClipEntry
import com.beeper.android.messageformat.composer.readComposerContent
import com.beeper.android.messageformat.markdown.MarkdownFeature
import com.beeper.android.messageformat.markdown.MatrixMarkdownContent
import com.beeper.android.messageformat.markdown.MatrixMarkdownParser
import io.element.android.features.messages.impl.timeline.EventFocusResult
import io.element.android.features.messages.impl.timeline.ScTimelineController
import io.element.android.features.messages.impl.timeline.TimelineItemsState
import io.element.android.libraries.core.coroutine.childScope
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.EventId
import io.element.android.libraries.matrix.api.core.RoomAlias
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.UniqueId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.core.toRoomIdOrAlias
import io.element.android.libraries.matrix.api.encryption.identity.IdentityState
import io.element.android.libraries.matrix.api.encryption.identity.IdentityStateChange
import io.element.android.libraries.matrix.api.encryption.identity.isAViolation
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.media.MediaUploadHandler
import io.element.android.libraries.matrix.api.room.CreateTimelineParams
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.room.JoinedRoom
import io.element.android.libraries.matrix.api.room.MessageEventType
import io.element.android.libraries.matrix.api.room.Receipts
import io.element.android.libraries.matrix.api.room.RoomInfo
import io.element.android.libraries.matrix.api.room.RoomMembershipState
import io.element.android.libraries.matrix.api.room.powerlevels.permissionsFlow
import io.element.android.libraries.matrix.api.room.preview.RoomPreviewInfo
import io.element.android.libraries.matrix.api.room.roomMembers
import io.element.android.libraries.matrix.api.timeline.MatrixTimelineItem
import io.element.android.libraries.matrix.api.timeline.ReceiptType
import io.element.android.libraries.matrix.api.timeline.Timeline
import io.element.android.libraries.matrix.api.timeline.item.EventThreadInfo
import io.element.android.libraries.matrix.api.timeline.item.event.AudioMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.EventOrTransactionId
import io.element.android.libraries.matrix.api.timeline.item.event.EventTimelineItem
import io.element.android.libraries.matrix.api.timeline.item.event.FileMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.FormattedBody
import io.element.android.libraries.matrix.api.timeline.item.event.GalleryMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.ImageMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.InReplyTo
import io.element.android.libraries.matrix.api.timeline.item.event.LocalEventSendState
import io.element.android.libraries.matrix.api.timeline.item.event.LocationMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.MessageContent
import io.element.android.libraries.matrix.api.timeline.item.event.MessageFormat
import io.element.android.libraries.matrix.api.timeline.item.event.MessageTypeWithAttachment
import io.element.android.libraries.matrix.api.timeline.item.event.OtherMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.PollContent
import io.element.android.libraries.matrix.api.timeline.item.event.ProfileChangeContent
import io.element.android.libraries.matrix.api.timeline.item.event.RedactedContent
import io.element.android.libraries.matrix.api.timeline.item.event.StickerContent
import io.element.android.libraries.matrix.api.timeline.item.event.StickerMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.TextLikeMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.UnknownContent
import io.element.android.libraries.matrix.api.timeline.item.event.VideoMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.VoiceMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.formattedBody
import io.element.android.libraries.matrix.api.timeline.item.event.getDisambiguatedDisplayName
import io.element.android.libraries.matrix.api.timeline.item.event.toEventOrTransactionId
import io.element.android.libraries.matrix.api.timeline.item.virtual.VirtualTimelineItem
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentHashMapOf
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toPersistentHashMap
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.async
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.dropWhile
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.getAndUpdate
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.jetbrains.compose.resources.getString
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_add_attachment
import shire.res.generated.resources.action_redact
import shire.res.generated.resources.action_redact_event_by_sender_prompt
import shire.res.generated.resources.action_redact_event_prompt
import shire.res.generated.resources.action_redact_message_by_sender_prompt
import shire.res.generated.resources.action_redact_message_prompt
import shire.res.generated.resources.action_report
import shire.res.generated.resources.action_report_event_prompt
import shire.res.generated.resources.command_copy_name_event_id
import shire.res.generated.resources.command_copy_name_event_source
import shire.res.generated.resources.command_copy_name_event_source_content
import shire.res.generated.resources.command_copy_name_formatted_message_content
import shire.res.generated.resources.command_copy_name_loaded_timeline
import shire.res.generated.resources.command_copy_name_message_content
import shire.res.generated.resources.command_copy_name_mxc
import shire.res.generated.resources.command_copy_name_url
import shire.res.generated.resources.command_event_name_fully_read_marker
import shire.res.generated.resources.command_event_name_own_read_receipt
import shire.res.generated.resources.command_event_name_reply
import shire.res.generated.resources.command_fetching_state
import shire.res.generated.resources.command_loading_event
import shire.res.generated.resources.command_loading_timeline_at
import shire.res.generated.resources.hint_poll_ended
import shire.res.generated.resources.thread_in
import shire.res.generated.resources.toast_attachment_download_path_success
import shire.res.generated.resources.toast_attachment_download_success
import java.io.File
import java.lang.IllegalArgumentException
import java.net.URI
import java.util.concurrent.atomic.AtomicReference
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.math.max
import kotlin.time.Duration.Companion.milliseconds
import kotlin.uuid.Uuid

private const val TYPING_NOTICE_REPEAT_INTERVAL = 5000L
private const val URL_PREVIEW_PREFETCH_WINDOW = 5

data class TimestampSettings(
    val renderAuthenticityNotGuaranteed: Boolean = true,
    val renderSenderMismatch: Boolean = true,
    val renderUnsignedDevice: Boolean = true,
)

private data class ComposerSettings(
    val autoHideComposer: Boolean,
) {
    companion object {
        fun from(lookup: (ScPref<*>) -> Any?) = ComposerSettings(
            autoHideComposer = ScPrefs.AUTO_HIDE_COMPOSER.safeLookup(lookup),
        )
    }
}

sealed interface EventJumpTarget {
    val renavigationCount: Int
    data class Event(
        val eventId: EventId,
        val highlight: Boolean = true,
        override val renavigationCount: Int = 0,
    ) : EventJumpTarget {
        override fun withRenavigationCount(count: Int) = if (renavigationCount == count) this else copy(renavigationCount = count)
    }
    data class Index(
        val index: Int,
        override val renavigationCount: Int = 0,
    ) : EventJumpTarget {
        override fun withRenavigationCount(count: Int) = if (renavigationCount == count) this else copy(renavigationCount = count)
    }
    fun withRenavigationCount(count: Int): EventJumpTarget
    fun navigateFrom(old: EventJumpTarget?): EventJumpTarget {
        return if (old == null) {
            this
        } else if (old.withRenavigationCount(0) == this.withRenavigationCount(0)) {
            withRenavigationCount(max(renavigationCount, old.renavigationCount) + 1)
        } else {
            this
        }
    }
}

private fun buildScTimelineFilterSettings(lookup: (ScPref<*>) -> Any?) = ScTimelineFilterSettings(
    showHiddenEvents = ScPrefs.VIEW_HIDDEN_EVENTS.safeLookup(lookup),
    showRedactions = ScPrefs.VIEW_REDACTIONS.safeLookup(lookup),
    preferHideThreadedEvents = !ScPrefs.THREAD_REPLIES_IN_MAIN_TIMELINE.safeLookup(lookup),
    showMembershipEventsInPublicRooms = ScPrefs.VIEW_MEMBERSHIP_EVENTS_IN_PUBLIC_ROOMS.safeLookup(lookup),
    insertReadMarkerItem = ScPrefs.ALWAYS_SHOW_SDK_UNREAD_LINE.safeLookup(lookup),
)

data class ConversationPermissions(
    val canSendMessages: Boolean,
    val canSendReactions: Boolean,
    val canRedactOwn: Boolean,
    val canRedactOther: Boolean,
    val canPingRoom: Boolean,
    // TODO more
)

interface RoomPreviewViewModel {
    val sessionId: SessionId
    val roomId: RoomId
    val timelineParams: CreateTimelineParams?
    val alias: RoomAlias?
    val joinServerNames: List<String>?
    val roomInfo: StateFlow<RoomInfo?>
    val roomPreview: StateFlow<RoomPreviewInfo?>
    val roomContextSuggestionsProvider: RoomContextSuggestionsProvider
    val roomActionProvider: RoomActionProvider
    val inviterMutualRoomsProvider: MutualRoomsProvider?
}

data class FullyReadEventState(
    val readMarker: EventId?,
    val renderedEvent: EventId? = readMarker,
    val usedAsJumpTarget: Boolean = false,
    val awaitingRender: Boolean = false,
) {
    fun has(eventId: EventId?) = eventId != null && (readMarker == eventId || renderedEvent == eventId)
    companion object {
        suspend fun from(
            eventId: EventId?,
            timelineState: TimelineItemsState,
            asJumpTarget: Boolean,
        ): FullyReadEventState {
            val renderedEvent = eventId?.let {
                timelineState.sourceTimelines.firstNotNullOfOrNull { timeline ->
                    timeline.resolveEventToRendered(eventId)
                }
            }
            return FullyReadEventState(
                readMarker = eventId,
                renderedEvent = renderedEvent,
                usedAsJumpTarget = asJumpTarget,
                awaitingRender = asJumpTarget && eventId != null && renderedEvent == null,
            )
        }
    }
}

@OptIn(ExperimentalCoroutinesApi::class, FlowPreview::class)
class ConversationViewModel(
    override val sessionId: SessionId,
    override val roomId: RoomId,
    override val timelineParams: CreateTimelineParams?,
    override val alias: RoomAlias?,
    override val joinServerNames: List<String>?,
    val preferOpenAtUnread: Boolean?,
    private val scPreferencesStore: ScPreferencesStore = RevengePrefs,
) : ViewModel(),TitleProvider, SearchProvider, UserIdSuggestionsProvider, ComposerViewModel, RoomPreviewViewModel, EventActionViewModel {
    private val log = Logger.withTag("ChatView/$roomId")

    private val initialTargetEvent: EventId? =
        (timelineParams as? CreateTimelineParams.Focused)?.focusedEventId

    private val loadStateHolder = LoadStateHolder(
        LoadCheckPoint.Client(sessionId),
        LoadCheckPoint.Room,
        LoadCheckPoint.Timeline,
        LoadCheckPoint.TimelineItems,
    )
    val loadState = loadStateHolder.state

    private val searchQuery = MutableStateFlow<String?>(null)

    private val clientFlow = UiState.selectClient(sessionId, viewModelScope, loadStateHolder)

    private val _targetEvent = MutableStateFlow<EventJumpTarget?>(
        initialTargetEvent?.let(EventJumpTarget::Event) ?: EventJumpTarget.Index(0)
    )
    val targetEvent = _targetEvent.asStateFlow()

    private val effectiveInitialEventId = viewModelScope.async {
        if (timelineParams == null && (preferOpenAtUnread ?: scPreferencesStore.getSetting(ScPrefs.OPEN_AT_UNREAD))) {
            loadStateHolder.addExpectedBefore(LoadCheckPoint.Timeline, LoadCheckPoint.ReadMarker)
            val client = clientFlow.filterNotNull().first()
            // Rust SDK requires
            val fullyReadEventId = client.getRoomAccountData(roomId, "m.fully_read")
                .mapCatching {
                    it?.let {
                        Json.parseToJsonElement(it).jsonObject["event_id"]?.jsonPrimitive?.contentOrNull
                            ?.let(::EventId)
                    }
                }
                .also { loadStateHolder.handleResult(LoadCheckPoint.ReadMarker, it) }
                .getOrNull()
            if (fullyReadEventId != null) {
                _targetEvent.emit(EventJumpTarget.Event(fullyReadEventId, highlight = false))
                fullyReadEventId
            } else {
                null
            }
        } else {
            initialTargetEvent
        }
    }

    private val timelineFilterSettings = scPreferencesStore.combinedSettingFlow { lookup ->
        buildScTimelineFilterSettings(lookup)
    }.stateIn(
        viewModelScope, SharingStarted.Eagerly,
        buildScTimelineFilterSettings { scPreferencesStore.getCachedOrDefaultValue(it) }
    )

    private val roomInvalidationFlow = MutableStateFlow(0)

    private val baseRoom = combine(
        clientFlow,
        timelineFilterSettings,
        roomInvalidationFlow,
    ) { client, settings, _ ->
        if (client == null) return@combine null
        client.getJoinedRoom(roomId, settings)?.let {
            loadStateHolder.set(LoadCheckPoint.Room, CheckpointLoadState.LOADED)
            return@combine it
        }
        // Fallback to show room preview
        client.getRoom(roomId)?.let {
            loadStateHolder.set(LoadCheckPoint.Room, CheckpointLoadState.LOADED_FALLBACK)
            return@combine it
        }
        loadStateHolder.set(LoadCheckPoint.Room, CheckpointLoadState.FAILED)
        null
    }
        .flowClosable()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val joinedRoom = baseRoom
        .map { it as? JoinedRoom }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    override val roomInfo = baseRoom.dropWhile { it == null }.flatMapLatest {
        it?.roomInfoFlow ?: flowOf(null)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        RevengeRoomListDataSource.cachedRoom(sessionId, roomId)?.summary?.info
    )

    val typingUsers = joinedRoom.flatMapLatest { joined ->
        joined?.roomTypingMembersFlow?.map { it.toPersistentList() } ?: flowOf(null)
    }

    private val identityStateChanges = joinedRoom.flatMapLatest { joined ->
        joined?.identityStateChangesFlow ?: flowOf(null)
    }

    val identityStateViolations = identityStateChanges.map {
        it?.filter { it.identityState.isAViolation() }?.toPersistentList()
    }

    private val notJoinedRoom = combine(
        loadStateHolder.state,
        roomInfo,
    ) { loadState, info ->
        info != null && info.currentUserMembership != CurrentUserMembership.JOINED ||
                loadState.any { it.checkpoint is LoadCheckPoint.Room && it.state == CheckpointLoadState.FAILED }
    }.distinctUntilChanged().combine(clientFlow) { needsPreview, client ->
        client ?: return@combine null
        if (needsPreview) {
            loadStateHolder.addExpected(LoadCheckPoint.RoomPreview(joinServerNames))
            loadStateHolder.removeExpected(LoadCheckPoint.Timeline, LoadCheckPoint.TimelineItems)
            val roomIdOrAlias = alias?.takeIf { joinServerNames.isNullOrEmpty() }?.toRoomIdOrAlias() ?: roomId.toRoomIdOrAlias()
            client.getRoomPreview(roomIdOrAlias, joinServerNames.orEmpty()).also {
                loadStateHolder.handleResult(LoadCheckPoint.RoomPreview(joinServerNames), it)
            }.onFailure {
                log.e("Failed to get preview room: $it", it)
            }.getOrNull()
        } else {
            null
        }
    }
        .flowClosable()
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    override val roomPreview: StateFlow<RoomPreviewInfo?> = notJoinedRoom
        .map { it?.previewInfo }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    override val inviterMutualRoomsProvider = MutualRoomsProvider(
        sessionId = sessionId,
        userId = roomInfo.map { it?.inviter?.userId },
        scope = viewModelScope,
        client = clientFlow,
        loadStateHolder = loadStateHolder,
    )

    private val _highlightedActionEventId = MutableStateFlow<EventOrTransactionId?>(null)
    val highlightedActionEventId = _highlightedActionEventId.asStateFlow()

    val roomPermissions = joinedRoom.flatMapLatest { room ->
        room?.permissionsFlow(null) {
            ConversationPermissions(
                canSendMessages = it.canOwnUserSendMessage(MessageEventType.RoomMessage),
                canSendReactions = it.canOwnUserSendMessage(MessageEventType.Reaction),
                canRedactOwn = it.canOwnUserRedactOwn(),
                canRedactOther = it.canOwnUserRedactOther(),
                canPingRoom = it.canOwnUserTriggerRoomNotification(),
            )
        } ?: flowOf(null)
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val composerSettings = scPreferencesStore.combinedSettingFlow { lookup ->
        ComposerSettings.from(lookup)
    }.stateIn(
        viewModelScope, SharingStarted.Eagerly,
        ComposerSettings.from { scPreferencesStore.getCachedOrDefaultValue(it) }
    )

    private val shouldSendTypingIndicators = scPreferencesStore.combinedSettingFlow { lookup ->
        Pair(
            ScPrefs.SEND_TYPING_NOTICE.safeLookup(lookup),
            ScPrefs.DISABLE_SEND_TYPING_NOTICE_IN_PUBLIC_ROOMS.safeLookup(lookup),
        )
    }.combine(roomInfo) { (sendTyping, disableInPublic), info ->
        when {
            info == null -> false
            !sendTyping -> false
            info.isPublic != false -> !disableInPublic
            else -> true
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, false)

    private val currentUrlPreviewStateProvider = AtomicReference<UrlPreviewStateProvider?>(null)
    val urlPreviewStateProvider = combine(
        clientFlow,
        scPreferencesStore.combinedSettingFlow { lookup ->
            Pair(
                ScPrefs.URL_PREVIEWS.safeLookup(lookup),
                ScPrefs.URL_PREVIEWS_IN_E2EE_ROOMS.safeLookup(lookup),
            )
        },
        roomInfo,
    ) { client, (enable, enableInE2ee), info ->
        client?.takeIf { enable && (enableInE2ee || (info?.isEncrypted == false)) }
    }.distinctUntilChanged().map { client ->
        client?.let {
            UrlPreviewStateProvider(
                urlPreviewProvider = UrlPreviewProvider(client),
                scope = viewModelScope.childScope(Dispatchers.IO, "urlPreviews"),
            )
        }.also {
            currentUrlPreviewStateProvider.getAndSet(it)?.clear()
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    private val _mediaPolicy = MutableStateFlow<ShowMediaPolicy>(ShowMediaPolicy.OptIn())
    val mediaPolicy = _mediaPolicy.asStateFlow()

    override val roomContextSuggestionsProvider = RoomContextSuggestionsProvider(
        sessionId = sessionId,
        roomId = roomId,
        peekRoom = { baseRoom.value },
    )

    private val timelineController = joinedRoom.map { room ->
        room ?: return@map null
        // Focusing on a certain event still uses same live timeline but initially detach,
        // while media and threads replace the live one too.
        when (timelineParams) {
            null,
            is CreateTimelineParams.Focused -> {
                val initialEventId = effectiveInitialEventId.await()
                    ?: return@map ScTimelineController(room, scPreferencesStore)

                val filterSettings = timelineFilterSettings.value
                val preferHideThreadedEvents = filterSettings.preferHideThreadedEvents
                    ?: !ScPrefs.THREAD_REPLIES_IN_MAIN_TIMELINE.defaultValue
                // Try using live timeline anyway if we're allowed to.
                // Note that for arbitrary events we may want to switch to thread timeline mode automatically,
                // so only do this for open-at-unread functionality.
                val alwaysAllowLiveTimeline = timelineParams == null || !preferHideThreadedEvents

                if (alwaysAllowLiveTimeline) {
                    val ts = System.currentTimeMillis()
                    room.liveTimeline.resolveEventToRendered(initialEventId)?.let { resolvedEventId ->
                        if (room.liveTimeline.timelineItems.firstOrNull()
                                ?.any { (it as? MatrixTimelineItem.Event)?.eventId == resolvedEventId } == true
                        ) {
                            log.d("Focused event $initialEventId can be resolved live (check took ${System.currentTimeMillis() - ts}ms)")
                            return@map ScTimelineController(room, scPreferencesStore)
                        } else {
                            log.d("Focused event $initialEventId can be resolved but not looked up live (check took ${System.currentTimeMillis() - ts}ms)")
                        }
                    } ?: run {
                        log.d("Focused event $initialEventId can not be resolved live (check took ${System.currentTimeMillis() - ts}ms)")
                    }
                }

                if (alwaysAllowLiveTimeline) {
                    room.createTimeline(
                        CreateTimelineParams.Focused(initialEventId),
                        filterSettings,
                    ).onFailure {
                        if (it is CancellationException) throw it
                    }.map {
                        ScTimelineController(room, scPreferencesStore, initialDetachedTimeline = it)
                    }
                } else {
                    val threadId = room.threadRootIdForEvent(initialEventId)
                        .onFailure {
                            if (it is CancellationException) throw it
                            log.e("Failed to resolve thread ID on initial event $initialEventId", it)
                        }
                        .getOrNull()
                    val liveTimeline = if (threadId == null) {
                        room.liveTimeline
                    } else {
                        room.createTimeline(CreateTimelineParams.Threaded(threadId), filterSettings)
                            .onFailure {
                                if (it is CancellationException) throw it
                                log.e("Failed to create threaded timeline for initial event $initialEventId, thread $threadId", it)
                            }
                            .getOrNull() ?: room.liveTimeline
                    }
                    room.createTimeline(
                        CreateTimelineParams.Focused(initialEventId),
                        filterSettings,
                    ).onFailure {
                        if (it is CancellationException) throw it
                    }.map {
                        ScTimelineController(room, scPreferencesStore, liveTimeline = liveTimeline, initialDetachedTimeline = it)
                    }
                }.getOrElse {
                    log.e("Failed to focus on event $initialEventId", it)
                    ScTimelineController(room, scPreferencesStore)
                }
            }
            else -> {
                room.createTimeline(
                    timelineParams,
                    timelineFilterSettings.value,
                ).onFailure {
                    if (it is CancellationException) throw it
                    log.e("Failed to get special timeline via $timelineParams", it)
                }.map {
                    ScTimelineController(room, scPreferencesStore, it)
                }.getOrNull()
            }
        }
    }
        .flowClosable()
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    override fun onCleared() {
        if (shouldSendTypingIndicators.value) {
            val room = joinedRoom.value
            if (room != null) {
                viewModelScope.launch {
                    room.typingNotice(false)
                }
            }
        }
        timelineController.value?.close()
        currentUrlPreviewStateProvider.getAndSet(null)?.clear()
    }

    val activeTimelineState = timelineController.flatMapLatest {
        it?.timelineState ?: flowOf(null)
    }.onEach { state ->
        loadStateHolder.set(LoadCheckPoint.Timeline, state.asCheckpointLoadedOrPending())
        if (state != null) {
            viewModelScope.launch(Dispatchers.IO) {
                refetchFullyRead(state)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    // Thread ID is either decided on room open, or on focused event's thread if not shown in main timeline
    val threadId = activeTimelineState.map {
        val mode = it?.preferredTimeline?.mode
        if (mode == null) {
            (timelineParams as? CreateTimelineParams.Threaded)?.threadRootEventId
        } else {
            (mode as? Timeline.Mode.Thread)?.threadRootId
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        (timelineParams as? CreateTimelineParams.Threaded)?.threadRootEventId
    )

    private val rawTimelineItems = activeTimelineState.map { state ->
        loadStateHolder.set(LoadCheckPoint.TimelineItems, state.asCheckpointLoadedOrPending())
        state?.items?.also { items ->
            // Try resolving rendered target event ID from each of the backing timelines
            state.sourceTimelines.firstOrNull {
                resolveTargetEvent(it, state.items)
            }
            if (items.isNotEmpty() && cachedFullyRead.value?.awaitingRender == true) {
                refetchFullyRead(state)
            }
        }
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    val activeTimeline = activeTimelineState.map { it?.preferredTimeline }
        .stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val threadRoot = combine(activeTimeline, threadId) { timeline, threadId ->
        timeline to threadId
    }.map { (timeline, threadRootId) ->
        if (timeline == null || threadRootId == null) {
            null
        } else {
            timeline.loadReplyDetails(EventId(threadRootId.value))
        }
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        null,
    )

    /**
     * @return Whether successful (nothing to do counts as success), such that false indicates a retry may help later.
     */
    private suspend fun resolveTargetEvent(timeline: Timeline, timelineItems: List<MatrixTimelineItem>): Boolean {
        val target = _targetEvent.value as? EventJumpTarget.Event ?: return true
        if (timelineItems.any { (it as? MatrixTimelineItem.Event)?.eventId == target.eventId }) return true

        val renderedEvent = timeline.resolveEventToRendered(target.eventId) ?: return false
        _targetEvent.update { current ->
            if (current == target) target.copy(eventId = renderedEvent) else current
        }
        return true
    }

    private val _cachedFullyRead = MutableStateFlow<FullyReadEventState?>(null)
    val cachedFullyRead = _cachedFullyRead.asStateFlow()

    private suspend fun refetchFullyRead(
        timelineState: TimelineItemsState? = activeTimelineState.value,
        awaitingRender: Boolean = cachedFullyRead.value?.awaitingRender ?: false,
    ): FullyReadEventState? {
        timelineState ?: return null
        val timeline = timelineState.preferredTimeline
        val cached = cachedFullyRead.value
        val eventId = when {
            timeline.mode !is Timeline.Mode.Thread ->
                timeline.fullyReadEventId()?.let(::EventId) ?: return null
            cached != null -> cached.readMarker
            else -> timeline.latestUserReceiptEventId(sessionId.value)?.let(::EventId)
        }
        return FullyReadEventState.from(eventId, timelineState, awaitingRender).also {
            _cachedFullyRead.value = it
        }
    }

    private val _latestSeenMessage = MutableStateFlow<EventId?>(null)
    val latestSeenMessage = _latestSeenMessage.asStateFlow()
    private val latestSentReadReceipt = MutableStateFlow<EventId?>(null)
    @OptIn(ExperimentalAtomicApi::class)
    private val bypassMarkReadOnRoomClose = AtomicBoolean(false)
    private val _hasSeenUnreadLine = MutableStateFlow(false)
    val hasSeenUnreadLine = _hasSeenUnreadLine.asStateFlow()

    fun markUnreadLineSeen() {
        _hasSeenUnreadLine.value = true
    }

    private fun getAutoReadReceiptType(setting: String, roomInfo: RoomInfo?): ReceiptType? {
        val type = tryOrNull { ScPrefs.AutoMarkAsReadReceiptType.valueOf(setting) }
        if (type == null) {
            log.e { "Invalid read receipt type setting: $setting" }
            return null
        }
        return when (type) {
            ScPrefs.AutoMarkAsReadReceiptType.PUBLIC -> ReceiptType.READ
            ScPrefs.AutoMarkAsReadReceiptType.PRIVATE -> ReceiptType.READ_PRIVATE
            ScPrefs.AutoMarkAsReadReceiptType.PRIVATE_IN_PUBLIC_ROOMS -> if (roomInfo?.isPublic == false) {
                ReceiptType.READ
            } else {
                ReceiptType.READ_PRIVATE
            }
        }
    }

    @OptIn(ExperimentalAtomicApi::class)
    fun onUiDispose() {
        if (bypassMarkReadOnRoomClose.compareAndSet(expectedValue = true, newValue = false)) {
            log.i { "One-time skip mark read on dispose" }
            return
        }
        val autoReceiptsTriggerSetting = scPreferencesStore.getCachedOrDefaultValue(ScPrefs.AUTO_MARK_AS_READ_TRIGGER)
        val autoReceiptsTrigger = tryOrNull {
            ScPrefs.AutoMarkAsReadTrigger.valueOf(autoReceiptsTriggerSetting)
        }
        if (autoReceiptsTrigger == null) {
            log.e { "Invalid read trigger setting: $autoReceiptsTriggerSetting" }
            return
        }
        if (autoReceiptsTrigger == ScPrefs.AutoMarkAsReadTrigger.NEVER) return
        val latest = _latestSeenMessage.value ?: return
        val receiptType = getAutoReadReceiptType(
            scPreferencesStore.getCachedOrDefaultValue(ScPrefs.AUTO_MARK_AS_READ_READ_RECEIPT_TYPE),
            roomInfo.value,
        ) ?: return
        val threadId = threadId.value
        GlobalActionsScope.launch {
            // Fresh room so receipts still get sent while the VM gets closed and cleaned up
            clientFlow.value?.getRoom(roomId)?.use { room ->
                platformAutoDismissNotification(sessionId, roomId, listOf(latest))
                val result = if (threadId != null) {
                    _cachedFullyRead.value = FullyReadEventState(latest)
                    room.sendSingleReadReceipt(receiptType, latest, threadId)
                } else {
                    room.sendMultipleReceipts(
                        Receipts(
                            fullyRead = latest,
                            publicReadReceipt = if (receiptType == ReceiptType.READ) latest else null,
                            privateReadReceipt = if (receiptType == ReceiptType.READ_PRIVATE) latest else null,
                        )
                    )
                }
                result
                    .onFailure { log.e("Failed to set read markers on UI dispose", it) }
                    .onSuccess { latestSentReadReceipt.value = latest }
            }
        }
    }

    val debugLines: StateFlow<ImmutableMap<Int, List<TimelineItemDebugLineInstance>>> = combine(
        scPreferencesStore.settingFlow(ScPrefs.SHOW_DEV_INFOS),
        activeTimelineState,
        latestSeenMessage,
        latestSentReadReceipt
    ) { enabled, state, latestRead, latestSentReceipt ->
        if (enabled) {
            val latestSentReceiptIndex = latestSentReceipt?.let {
                state?.items?.indexOfFirst { (it as? MatrixTimelineItem.Event)?.eventId == latestSentReceipt }
            }
            val latestReadIndex = latestRead?.takeIf { it != latestSentReceipt }?.let {
                state?.items?.indexOfFirst { (it as? MatrixTimelineItem.Event)?.eventId == latestRead }
            }
            listOfNotNull(
                state?.mergeOffset?.let { it to TimelineItemDebugLineInstance.LiveTimeline },
                latestSentReceiptIndex?.let { it to TimelineItemDebugLineInstance.TrackedRead },
                latestReadIndex?.let { it to TimelineItemDebugLineInstance.PendingTrackedRead },
            ).groupBy(keySelector = { it.first }, valueTransform = { it.second }).toPersistentMap()
        } else {
            persistentMapOf()
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(), persistentMapOf())

    data class TimelineItemsFilteredState(
        val items: ImmutableList<ScTimelineItem>?,
        val query: String?,
    )

    val timelineItemsState = combine(
        rawTimelineItems,
        searchQuery
    ) { items, query ->
        if (query.isNullOrBlank() || items == null) {
            items
        } else {
            items.flatMap {
                when (it) {
                    is MatrixTimelineItem.Event -> {
                        if (it.event.content.matchesSearch(query)) {
                            listOf(
                                MatrixTimelineItem.Virtual(
                                    UniqueId("search_date_${it.eventId}"),
                                    VirtualTimelineItem.DayDivider(it.event.timestamp),
                                ),
                                it,
                            )
                        } else {
                            emptyList()
                        }
                    }

                    is MatrixTimelineItem.Virtual -> {
                        // Only show room beginning and paging indicator virtual items during search
                        when (it.virtual) {
                            is VirtualTimelineItem.LoadingIndicator,
                            VirtualTimelineItem.RoomBeginning,
                            VirtualTimelineItem.LastForwardIndicator -> listOf(it)

                            is VirtualTimelineItem.DayDivider,
                            VirtualTimelineItem.ReadMarker,
                            VirtualTimelineItem.TypingNotification -> emptyList()
                        }
                    }

                    is MatrixTimelineItem.Other -> emptyList()
                }
            }
        }?.map {
            it.toScTimelineItem(MessageFormatDefaults.parser, MessageFormatDefaults.parseStyle)
        }?.toPersistentList().let {
            TimelineItemsFilteredState(it, query)
        }
    }.flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    val forwardPaginationStatus = activeTimelineState
        .map { Pair(it?.preferredTimeline, it?.isLive) }
        .distinctUntilChanged().flatMapLatest { (preferredTimeline, isLive) ->
            preferredTimeline?.forwardPaginationStatus?.map {
                if (!it.hasMoreToLoad && isLive != true) {
                    it.copy(hasMoreToLoad = true)
                } else {
                    it
                }
            } ?: flowOf(null)
        }
    val backwardPaginationStatus = activeTimeline.flatMapLatest { it?.backwardPaginationStatus ?: flowOf(null) }

    fun isSearchActive() = !searchQuery.value.isNullOrBlank()

    fun trackSeenMessage(eventId: EventId, renderedItems: List<ScTimelineItem>) {
        if (isSearchActive()) return
        if (!hasSeenUnreadLine.value && scPreferencesStore.getCachedOrDefaultValue(ScPrefs.ONLY_MARK_READ_WHEN_FULLY_READ)) return
        val currentIndex = renderedItems.indexOfFirst { (it.item as? MatrixTimelineItem.Event)?.eventId == eventId }
        if (currentIndex < 0) return
        val previous = _latestSeenMessage.value ?: cachedFullyRead.value?.renderedEvent
        if (previous != null && previous != eventId) {
            // If the previously seen message is no longer part of the list, the new one wins.
            // (When in doubt, the server will prevent us from moving backwards, assuming behavior similar to MSC4446.)
            // Else, the more recent (lower index) of both wins, or the previous one if equal.
            val previousIndex = renderedItems.indexOfFirst { (it.item as? MatrixTimelineItem.Event)?.eventId == previous }
            if (previousIndex in 0..currentIndex) return
        }
        _latestSeenMessage.value = eventId
    }

    fun prefetchUrlPreviews(visibleLo: Int, visibleHi: Int) {
        val provider = urlPreviewStateProvider.value ?: return
        val items = timelineItemsState.value?.items ?: return
        val n = items.size
        if (n == 0) return
        val requireExplicitHttps = scPreferencesStore.getCachedOrDefaultValue(ScPrefs.URL_PREVIEWS_REQUIRE_EXPLICIT_LINKS)
        val lo = (visibleLo - URL_PREVIEW_PREFETCH_WINDOW).coerceIn(0, n - 1)
        val hi = (visibleHi + URL_PREVIEW_PREFETCH_WINDOW).coerceIn(0, n - 1)
        for (i in lo..hi) {
            val item = items[n - 1 - i]
            val bundledPreviews = ((item.item as? MatrixTimelineItem.Event)?.event?.content as? MessageContent)
                ?.type?.let {
                    when (it) {
                        is MessageTypeWithAttachment -> it.urlPreviews
                        is TextLikeMessageType -> it.urlPreviews
                        else -> null
                    }
                }
            if (bundledPreviews?.any { it.hasPreview() } == true) {
                continue
            }
            val url = item.messageMetadata?.preFormattedContent?.firstPreviewUrl(
                requireExplicitHttps,
                bundledPreviews?.mapNotNull { it.matchedUrl },
            ) ?: continue
            provider.getStateHolder(url).onRender()
        }
    }

    private val roomMembersState = joinedRoom.flatMapLatest { joined ->
        joined?.membersStateFlow ?: flowOf()
    }

    val roomMembers = roomMembersState.map {
        it.roomMembers()?.toImmutableList() ?: persistentListOf()
    }.stateIn(viewModelScope, SharingStarted.Lazily, persistentListOf())

    val roomMembersById = roomMembers.map {
        it.associateBy { it.userId }.toPersistentHashMap()
    }.stateIn(viewModelScope, SharingStarted.Lazily, persistentHashMapOf())

    val roomMemberPermissions = roomMemberPermissionsFlow(
        sessionId = sessionId,
        room = joinedRoom,
        roomMembersById = roomMembersById,
    ).stateIn(viewModelScope, SharingStarted.Lazily, null)

    private val imagePackProvider = ImagePackProvider(sessionId, roomId, viewModelScope)
    val imagePacks = imagePackProvider.imagePacks.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    override val userIdInRoomSuggestions: Flow<List<UserIdSuggestion>> = roomMembers.map {
        it.map {
            UserIdSuggestion(it.userId, it.displayName, it.membership)
        }
    }

    private val suggestedRoomVia = roomMembers.map {
        it.asSequence().mapNotNull {
            it.userId.domainName
        }.groupBy { it }
            .toList()
            .sortedByDescending { it.second.size }
            .map { it.first }
            .take(3).toList()
    }.stateIn(viewModelScope, SharingStarted.Lazily, null)

    // Collect tombstone event sender for improved via calculation
    private val tombstoneSender = combine(
        baseRoom,
        roomInfo,
    ) { room, info ->
        if (room == null || info?.successorRoom == null) {
            null
        } else {
            val rawTombstoneState = room.getRawState("m.room.tombstone", "").getOrNull()?.let {
                tryOrNull { Json.parseToJsonElement(it) }
            }
            rawTombstoneState?.jsonObject?.get("sender")?.jsonPrimitive?.contentOrNull?.let(::UserId)
        }
    }

    val successorRoomDestination = combine(
        baseRoom,
        roomInfo,
        suggestedRoomVia,
        tombstoneSender,
    ) { room, info, via, tombstoneSender ->
        room ?: return@combine null
        val successorRoom = info?.successorRoom ?: return@combine null
        // Need to figure out some via for joining reliably - try sender server for the tombstone event,
        // plus some common servers in this room
        val via = (listOfNotNull(tombstoneSender?.domainName) + via.orEmpty()).distinct()
        Destination.Conversation(
            sessionId = sessionId,
            roomId = successorRoom.roomId,
            joinServerNames = via,
            preferOpenAtUnread = false,
        )
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val draftKey = when (timelineParams) {
        // Accepted corner case: focused timelines can sometimes also end up threaded.
        // As long as sending still uses the timeline that's rendered here, not worth the effort of making
        // draftKey flowable; better to keep stable for the lifetime of the view model.
        is CreateTimelineParams.Focused,
        null -> DraftKey(sessionId, roomId, null)
        is CreateTimelineParams.Threaded -> DraftKey(sessionId, roomId, timelineParams.threadRootEventId)
        // No composer allowed
        else -> null
    }

    val modeSupportsComposer = draftKey != null

    private val preferredComposerFormat = scPreferencesStore
        .settingFlow(ScPrefs.PREFERRED_MESSAGE_FORMAT).map(String::toComposerFormatOrDefault)
        .distinctUntilChanged()
        .stateIn(
            viewModelScope,
            SharingStarted.Eagerly,
            scPreferencesStore.getCachedOrDefaultValue(ScPrefs.PREFERRED_MESSAGE_FORMAT).toComposerFormatOrDefault(),
        )

    override val composerState = DraftRepo.followComposerState(
        draftKey,
        roomPermissions,
    ).stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        draftKey?.let(DraftRepo::ensureDraftState)?.snapshot() ?: ComposerState.ComposerLessTimeline,
    )

    override val isSendInProgress = DraftRepo.followSendInProgress(draftKey)
        .stateIn(viewModelScope, SharingStarted.Eagerly, false)

    override val isLoadingAttachment = DraftRepo.followIsLoadingAttachment(draftKey)
        .stateIn(viewModelScope, SharingStarted.Lazily, false)

    override val textFieldState: StateFlow<MatrixMarkdownTextFieldState> = if (draftKey == null) {
        // Dummy
        flowOf(MatrixMarkdownTextFieldState())
    } else {
        DraftRepo.followComposerTextFieldState(draftKey)
    }.stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        draftKey?.let(DraftRepo::ensureDraftState)?.textFieldState ?: MatrixMarkdownTextFieldState(),
    )

    private val roomFeatures = joinedRoom.map { room ->
        room?.getRawState("com.beeper.room_features")?.getOrNull()?.singleOrNull()?.let {
            tryOrNull { ScJson.decodeFromString<RoomFeaturesEvent>(it) }?.content
        }
    }
    override val roomMarkdownFeatures = roomFeatures.map { roomFeatures ->
        roomFeatures?.formatting?.toSupportedMarkdownFeatures() ?: MarkdownFeature.ALL
    }.stateIn(viewModelScope, SharingStarted.Eagerly, MarkdownFeature.ALL)
    override val canPingRoom = combine(
        roomFeatures.map { it?.formatting?.allowRoomMentions() ?: true },
        roomPermissions.map { it?.canPingRoom ?: true },
        Boolean::and,
    ).stateIn(viewModelScope, SharingStarted.Eagerly, true)

    // May consider to update these more live at some point... if we care
    private val recentEmojis = clientFlow.mapLatest { client ->
        client?.getRecentEmojiUsages()
            ?.onFailure { log.w("Failed to load recent emojis", it) }
            ?.getOrNull()
            .orEmpty()
    }.stateIn(viewModelScope, SharingStarted.Eagerly, emptyList())

    private val composerSuggestionsProvider = ComposerSuggestionsProvider(
        queryFlow = composerState,
        userIdSuggestionsProvider = this,
        canPingRoomFlow = canPingRoom,
        imagePackFlow = imagePacks,
        recentEmojiFlow = recentEmojis,
    )
    override val composerSuggestions: StateFlow<ComposerSuggestionsState> =
        composerSuggestionsProvider.suggestionsState
            .stateIn(viewModelScope, SharingStarted.Eagerly, ComposerSuggestionsState())

    private val forceShowComposer = MutableStateFlow(false)
    val shouldShowComposer = combine(
        composerState,
        forceShowComposer,
        scPreferencesStore.settingFlow(ScPrefs.MINIMAL_MODE),
        roomInfo,
        roomPermissions,
        isLoadingAttachment,
    ) { state, force, minimalMode, info, permissions, loadingAttachment ->
        if (info?.successorRoom != null && permissions?.canSendMessages != true) {
            // We're already showing the room upgrade banner
            false
        } else {
            force || !minimalMode || !state.isEmpty() || loadingAttachment
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, forceShowComposer.value)

    private val bridgeInfo = roomInfo.map { info ->
        info?.bridgeState
    }.distinctUntilChanged()

    val timestampSettings = combine(
        scPreferencesStore.settingFlow(ScPrefs.HIDE_AUTHENTICITY_NOT_GUARANTEED),
        scPreferencesStore.settingFlow(ScPrefs.HIDE_MESSAGE_AUTHENTICITY_WARNINGS_IN_BRIDGED_CHATS),
        bridgeInfo,
    ) { hideAuthenticityNotGuaranteed, hideAuthenticityForBridgedChats, bridgeInfo ->
        val hideForBridgeChat = hideAuthenticityForBridgedChats && !bridgeInfo.isNullOrEmpty()
        TimestampSettings(
            renderAuthenticityNotGuaranteed = !hideAuthenticityNotGuaranteed && !hideForBridgeChat,
            renderSenderMismatch = !hideForBridgeChat,
            renderUnsignedDevice = !hideForBridgeChat,
        )
    }.stateIn(viewModelScope, SharingStarted.Lazily, TimestampSettings())

    override fun onComposerUpdate(auxState: DraftAuxState) {
        draftKey ?: return
        DraftRepo.update(draftKey, auxState)
    }

    override fun toggleStickerMode() {
        draftKey ?: return
        DraftRepo.update(draftKey) {
            it.copy(
                type = if (it.type == DraftType.STICKER) DraftType.TEXT else DraftType.STICKER,
                editEventId = null,
                initialBody = "",
                attachment = null
            )
        }
    }

    override fun sendMessage(context: ActionContext): ActionResult {
        draftKey ?: return ActionResult.Inapplicable
        val currentTimeline = activeTimeline.value
        if (currentTimeline == null) {
            log.e("Cannot send message on null timeline")
            return ActionResult.Failure("No timeline available for chat")
        }
        if (!DraftRepo.tryBeginSend(draftKey)) {
            return ActionResult.Inapplicable
        }
        var validatedDraft: DraftValue? = null
        try {
            validatedDraft = draftForSend(draftKey)
        } finally {
            if (validatedDraft == null) {
                DraftRepo.clearSendInProgress(draftKey)
            }
        }
        val draft = validatedDraft ?: return ActionResult.Inapplicable
        context.launchActionAsync(
            "sendMessage",
            GlobalActionsScope,
            Dispatchers.IO
        ) {
            val inReplyTo = draft.inReplyTo
            var sent = false
            try {
                val format = draft.formatOverride
                    ?: scPreferencesStore.getSetting(ScPrefs.PREFERRED_MESSAGE_FORMAT).toComposerFormatOrDefault()
                val text = draft.textContent.toFormattedDraft(format, roomMarkdownFeatures.value)
                val shouldSendAsPlaintext = text.formattedBody == null
                // In case user hasn't read the timeline yet, avoid stuck unread bugs caused by bugs
                // with implicit read receipts and local echos.
                // Shouldn't really matter if it's a private or public RR since we're about to send a message anyway,
                // but since this should only do anything at all if we didn't send a RR before, defaulting to private
                // should be more meaningful in case later actions fail.
                GlobalActionsScope.launch {
                    platformDismissNotification(sessionId, roomId)
                    // currentTimeline may not be live, but we want to mark the live one as read.
                    val timeline = joinedRoom.value?.liveTimeline ?: return@launch
                    timeline.markAsRead(ReceiptType.READ_PRIVATE)
                        .onFailure { log.e("Forwarding the RR on message send failed", it) }
                        .onSuccess { log.d("Advanced the RR on message send") }
                    if (scPreferencesStore.getSetting(ScPrefs.MARK_FULLY_READ_ON_MESSAGE_SEND)) {
                        timeline.markAsRead(ReceiptType.FULLY_READ)
                            .onFailure { log.e("Forwarding the RM on message send failed", it) }
                            .onSuccess { log.d("Advanced the RM on message send") }
                    }
                }
                val result = run result@{
                    when (draft.type) {
                        DraftType.TEXT -> {
                            if (inReplyTo != null) {
                                currentTimeline.replyMessage(
                                    repliedToEventId = inReplyTo.eventId,
                                    body = text.body,
                                    htmlBody = text.formattedBody,
                                    plaintext = shouldSendAsPlaintext,
                                    intentionalMentions = text.intentionalMentions,
                                )
                            } else {
                                currentTimeline.sendMessage(
                                    body = text.body,
                                    htmlBody = text.formattedBody,
                                    asPlainText = shouldSendAsPlaintext,
                                    intentionalMentions = text.intentionalMentions,
                                )
                            }
                        }

                        DraftType.NOTICE -> {
                            currentTimeline.sendNotice(
                                body = text.body,
                                htmlBody = text.formattedBody,
                                plaintext = shouldSendAsPlaintext,
                                intentionalMentions = text.intentionalMentions,
                                inReplyToEventId = draft.inReplyTo?.eventId,
                            )
                        }

                        DraftType.EMOTE -> {
                            currentTimeline.sendEmote(
                                body = text.body,
                                htmlBody = text.formattedBody,
                                plaintext = shouldSendAsPlaintext,
                                intentionalMentions = text.intentionalMentions,
                                inReplyToEventId = draft.inReplyTo?.eventId,
                            )
                        }

                        DraftType.EDIT -> {
                            val editEventId = draft.editEventId ?: run {
                                return@result Result.failure(
                                    IllegalArgumentException("Tried to edit message without eventId")
                                )
                            }
                            currentTimeline.editMessage(
                                eventOrTransactionId = editEventId,
                                body = text.body,
                                htmlBody = text.formattedBody,
                                plaintext = shouldSendAsPlaintext,
                                intentionalMentions = text.intentionalMentions,
                            )
                        }

                        DraftType.EDIT_CAPTION -> {
                            val editEventId = draft.editEventId ?: run {
                                return@result Result.failure(
                                    IllegalArgumentException("Tried to edit caption without eventId")
                                )
                            }
                            currentTimeline.editCaption(
                                eventOrTransactionId = editEventId,
                                caption = text.body,
                                formattedCaption = text.formattedBody,
                                plaintext = shouldSendAsPlaintext,
                                intentionalMentions = text.intentionalMentions,
                            )
                        }

                        DraftType.REACTION -> {
                            val relatesToEventId = draft.inReplyTo?.eventId ?: run {
                                return@result Result.failure(
                                    IllegalArgumentException("Tried to react without message eventId")
                                )
                            }
                            if (draft.isValidReaction) {
                                // Can only send reactions on the original timeline we had them rendered :(
                                val relevantTimeline = relevantTimelineForEvent(relatesToEventId.toEventOrTransactionId())
                                    ?: currentTimeline
                                relevantTimeline.toggleReaction(
                                    emoji = draft.fullBodyCustomEmote?.image?.uri ?: text.body,
                                    eventOrTransactionId = relatesToEventId.toEventOrTransactionId(),
                                )
                            } else {
                                null
                            }
                        }

                        DraftType.STICKER -> {
                            val sticker = draft.fullBodyCustomEmote?.takeIf { draft.isValidSticker }
                            if (sticker != null) {
                                currentTimeline.sendSticker(
                                    body = sticker.image.alt
                                        ?: sticker.image.emoteShortcode
                                        ?: sticker.image.title
                                        ?: sticker.image.id,
                                    url = sticker.image.uri,
                                    info = sticker.toSdkImageInfo(),
                                    inReplyToEventId = draft.inReplyTo?.eventId,
                                )
                            } else {
                                null
                            }
                        }

                        DraftType.ATTACHMENT -> {
                            val caption = text.body.takeIf { it.isNotBlank() }
                            val attachment = draft.attachment
                                ?: return@result Result.failure(IllegalStateException("No attachment attached"))
                            val file = when (val source = attachment.source) {
                                is DraftAttachmentSource.Local -> source.file
                                is DraftAttachmentSource.Remote -> {
                                    val media = source.mediaSource
                                    val fileName = source.filename.orEmpty()
                                    val formattedCaption = text.formattedBody?.let {
                                        FormattedBody(MessageFormat.HTML, it)
                                    }
                                    val message = when (attachment) {
                                        is Attachment.Audio -> AudioMessageType(
                                            filename = fileName,
                                            caption = caption,
                                            formattedCaption = formattedCaption,
                                            source = media,
                                            info = attachment.audioInfo,
                                        )
                                        is Attachment.Generic -> FileMessageType(
                                            filename = fileName,
                                            caption = caption,
                                            formattedCaption = formattedCaption,
                                            source = media,
                                            info = attachment.fileInfo,
                                        )
                                        is Attachment.Image -> ImageMessageType(
                                            filename = fileName,
                                            caption = caption,
                                            formattedCaption = formattedCaption,
                                            source = media,
                                            info = attachment.imageInfo,
                                        )
                                        is Attachment.Video -> VideoMessageType(
                                            filename = fileName,
                                            caption = caption,
                                            formattedCaption = formattedCaption,
                                            source = media,
                                            info = attachment.videoInfo,
                                        )
                                    }
                                    return@result currentTimeline.sendRemoteAttachment(
                                        attachment = message,
                                        intentionalMentions = text.intentionalMentions,
                                        inReplyToEventId = draft.inReplyTo?.eventId,
                                    )
                                }
                            }
                            val formattedCaption = text.formattedBody
                            when (attachment) {
                                is Attachment.Audio -> {
                                    currentTimeline.sendAudio(
                                        file = file,
                                        audioInfo = attachment.audioInfo,
                                        caption = caption,
                                        formattedCaption = formattedCaption,
                                        intentionalMentions = text.intentionalMentions,
                                        plaintext = shouldSendAsPlaintext,
                                        inReplyToEventId = draft.inReplyTo?.eventId,
                                    )
                                }

                                is Attachment.Generic -> {
                                    currentTimeline.sendFile(
                                        file = file,
                                        fileInfo = attachment.fileInfo,
                                        caption = caption,
                                        formattedCaption = formattedCaption,
                                        intentionalMentions = text.intentionalMentions,
                                        plaintext = shouldSendAsPlaintext,
                                        inReplyToEventId = draft.inReplyTo?.eventId,
                                    )
                                }

                                is Attachment.Image -> {
                                    currentTimeline.sendImage(
                                        file = file,
                                        thumbnailFile = null, // TODO?
                                        imageInfo = attachment.imageInfo,
                                        caption = caption,
                                        formattedCaption = formattedCaption,
                                        intentionalMentions = text.intentionalMentions,
                                        plaintext = shouldSendAsPlaintext,
                                        inReplyToEventId = draft.inReplyTo?.eventId,
                                    )
                                }

                                is Attachment.Video -> {
                                    currentTimeline.sendVideoWithInMemoryThumbnail(
                                        file = file,
                                        thumbnail = attachment.thumbnail,
                                        videoInfo = attachment.videoInfo,
                                        caption = caption,
                                        formattedCaption = formattedCaption,
                                        intentionalMentions = text.intentionalMentions,
                                        plaintext = shouldSendAsPlaintext,
                                        inReplyToEventId = draft.inReplyTo?.eventId,
                                    )
                                }
                            }.scheduleAttachmentCleanup(attachment)
                        }

                        DraftType.CUSTOM_EVENT -> {
                            val room = joinedRoom.value ?: return@result Result.failure(
                                IllegalStateException("Room not ready")
                            )
                            val eventType = draft.customEventType ?: return@result Result.failure(
                                IllegalStateException("Tried to send custom event without type")
                            )
                            room.sendRaw(
                                eventType = eventType,
                                content = text.body,
                            )
                        }

                        DraftType.CUSTOM_STATE_EVENT -> {
                            val room = joinedRoom.value ?: return@result Result.failure(
                                IllegalStateException("Room not ready")
                            )
                            val eventType = draft.customEventType ?: return@result Result.failure(
                                IllegalStateException("Tried to send custom event without type")
                            )
                            room.sendRawState(
                                eventType = eventType,
                                stateKey = draft.stateKey ?: "",
                                content = text.body,
                            ).also {
                                if (it.isSuccess) {
                                    roomContextSuggestionsProvider.invalidateCachedState()
                                }
                            }
                        }
                    }
                }
                if (result == null) {
                    ActionResult.Inapplicable
                } else if (result.isSuccess) {
                    log.v("Message sent successfully in $roomId")
                    sent = true
                    platformOnMessageSent(sessionId, roomId)
                    if (draft.type.sendsNewTimelineMessage() &&
                        scPreferencesStore.getSetting(ScPrefs.SEND_JUMPS_TO_BOTTOM)
                    ) {
                        jumpToBottom()
                    }
                    ActionResult.Success()
                } else {
                    log.w("Failed to send message in $roomId", result.exceptionOrNull())
                    ActionResult.Failure("Failed to send message")
                }
            } finally {
                if (sent) {
                    DraftRepo.deleteDraft(draftKey)
                }
                DraftRepo.clearSendInProgress(draftKey)
            }
        }
        if (composerSettings.value.autoHideComposer || draft.type == DraftType.REACTION) {
            forceShowComposer.value = false
        }
        return ActionResult.Success()
    }

    private fun draftForSend(draftKey: DraftKey): DraftValue? {
        val draft = DraftRepo.lookupDraft(draftKey)?.snapshot() ?: return null
        val permissions = roomPermissions.value
        val canSend = if (draft.type == DraftType.REACTION) {
            permissions?.canSendReactions
        } else {
            permissions?.canSendMessages
        }
        if (canSend == false) return null
        if (draft.isEmpty() && (!draft.type.canSendEmpty() || !scPreferencesStore.getCachedOrDefaultValue(ScPrefs.ALLOW_EMPTY_MESSAGE_SEND))) {
            log.w("Refuse to send blank message")
            return null
        }
        draft.bodyValidationError()?.let {
            log.e("Refuse to send message with validation error: $it")
            return null
        }
        return draft
    }

    // Look up the timeline an event ID currently comes from, in case of split timelines.
    private fun relevantTimelineForEvent(id: EventOrTransactionId): Timeline? {
        val timelineState = activeTimelineState.value
        return if (timelineState?.prependedTimeline != null &&
            timelineState.mergeOffset > 0
        ) {
            val relatedItemIndex = timelineState.items.indexOfFirst {
                when (id) {
                    is EventOrTransactionId.Event -> (it as? MatrixTimelineItem.Event)?.eventId == id.eventId
                    is EventOrTransactionId.Transaction -> (it as? MatrixTimelineItem.Event)?.transactionId == id.id
                }

            }
            if (relatedItemIndex < timelineState.mergeOffset) {
                timelineState.prependedTimeline
            } else {
                timelineState.preferredTimeline
            }
        } else {
            timelineState?.preferredTimeline
        }
    }

    private fun findEventById(
        eventId: EventId,
        timelineState: TimelineItemsState? = activeTimelineState.value,
    ): MatrixTimelineItem.Event? = timelineState?.items?.firstNotNullOfOrNull {
        (it as? MatrixTimelineItem.Event)?.takeIf { it.eventId == eventId }
    }

    override fun clearAttachment(): ActionResult {
        draftKey ?: return ActionResult.Inapplicable
        if (DraftRepo.lookupDraft(draftKey)?.auxState?.attachment == null) {
            return ActionResult.Inapplicable
        }
        return DraftRepo.update(draftKey) {
            if (it.attachment == null) {
                it
            } else {
                it.copy(
                    attachment = null,
                    type = it.type.takeIf { it != DraftType.ATTACHMENT } ?: DraftType.TEXT,
                )
            }
        }.orActionInapplicable()
    }

    override fun clearComposer(clearHistory: Boolean): ActionResult {
        draftKey ?: return ActionResult.Inapplicable
        return if (clearHistory) {
            DraftRepo.replace(draftKey, DraftStateWrapper()).orActionInapplicable()
        } else {
            var changedText = false
            var changedAux = false
            DraftRepo.ensureDraftState(draftKey).textFieldState.edit {
                changedText = length > 0
                replace(0, length, "")
            }
            val newAux = DraftAuxState()
            DraftRepo.update(draftKey) {
                changedAux = it != newAux
                newAux
            }
            (changedText || changedAux).orActionInapplicable()
        }
    }

    private fun Result<MediaUploadHandler>.scheduleAttachmentCleanup(
        attachment: Attachment,
    ): Result<MediaUploadHandler> = also { result ->
        if (attachment.isFileAppOwned) {
            result.getOrNull()?.let { uploadHandler ->
                GlobalActionsScope.launch(Dispatchers.IO) {
                    uploadHandler.await()
                        .onFailure { log.w("Failed to upload attachment in $roomId", it) }
                    attachment.fileOrNull?.parentFile?.delete()
                }
            }
        }
    }

    override fun attachFile(context: ActionContext, path: String): Boolean {
        val file = try {
            File(URI(path))
        } catch (e: Exception) {
            log.w("Failed to parse file uri: $path", e)
            return false
        }
        return context.addAttachmentAsync {
            loadAttachmentFileIntoComposer(file)
        } is ActionResult.Success
    }

    override fun onConfirmSuggestion(suggestion: ComposerSuggestion): Boolean {
        draftKey ?: return false
        if (DraftRepo.isSendInProgress(draftKey)) return false
        val draft = composerState.value as? DraftValue ?: return false
        val completionEntity = draft.getCurrentCompletionEntity() ?: run {
            log.e { "Cannot confirm autosuggestion, mismatch with current composer state" }
            return false
        }

        val draftState = DraftRepo.ensureDraftState(draftKey)
        if (draftState.textFieldState.content.text != draft.textContent.text ||
            draftState.textFieldState.selection != draft.textSelection
        ) {
            log.e { "Suggestion insertion race?" }
            return false
        }
        val buildDraftEntity = suggestion.buildDraftEntity
        val shouldAppendSpace = suggestion.shouldAppendSpace
        if (buildDraftEntity == null) {
            val insertion = if (shouldAppendSpace) {
                suggestion.value + " "
            } else {
                suggestion.value
            }
            draftState.textFieldState.edit {
                replace(completionEntity.start, completionEntity.end, insertion)
            }
        } else {
            draftState.textFieldState.insertEntity(
                replaced = TextRange(completionEntity.start, completionEntity.end),
                visibleText = suggestion.value,
                entity = buildDraftEntity,
                textAfter = if (shouldAppendSpace) " " else "",
            )
        }
        if (suggestion is ComposerEmojiSuggestion) {
            clientFlow.value?.let { client ->
                client.sessionCoroutineScope.launch {
                    client.addRecentEmoji(suggestion.value)
                        .onFailure { log.w("Failed to record recent emoji", it) }
                }
            }
        }
        return true
    }

    val userProfile = clientFlow.flatMapLatest { it?.userProfile ?: flowOf(null) }

    override val composerRoomInfo: StateFlow<ComposerRoomInfo?> = combine(
        roomInfo,
        imagePacks,
    ) { info, imagePacks ->
        info?.let {
            ComposerRoomInfo(
                isEncrypted = info.isEncrypted,
                isPublic = info.isPublic,
                canSendStickers = imagePacks?.any { it.pack.supportsSticker } == true
            )
        }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    override val windowTitle: StateFlow<ComposableStringHolder?> = combine(
        roomInfo,
        roomPreview,
        userProfile,
        roomMembersById,
        threadId,
        threadRoot,
    ) { info, preview, user, roomMembers, threadId, threadRoot ->
        windowTitle(
            roomInfo = info,
            roomPreview = preview,
            accountUserDisplayName = user?.displayName,
            roomUserDisplayName = roomMembers[sessionId]?.displayName,
            sessionId = sessionId,
            isThread = threadId != null,
            threadRootText = (threadRoot as? InReplyTo.Ready)?.let { threadRoot ->
                EventTextFormat.eventToTextSuspend(
                    content = threadRoot.content,
                    messageMetadata = null,
                    senderProfile = threadRoot.senderProfile,
                    senderId = threadRoot.senderId,
                    stripNewlines = true,
                ).limit(80)

            }
        )
    }.filterNotNull().stateIn(viewModelScope, SharingStarted.Lazily, null)

    init {
        draftKey?.let { key ->
            viewModelScope.launch {
                combine(
                    composerState.map { (it as? DraftValue)?.inReplyTo as? InReplyTo.NotLoaded }.distinctUntilChanged(),
                    activeTimeline,
                ) { reply, timeline ->
                    if (reply == null || timeline == null) null else reply to timeline
                }.collectLatest { request ->
                    val (reply, timeline) = request ?: return@collectLatest
                    val preview = try {
                        when (val details = timeline.loadReplyDetails(reply.eventId)) {
                            is InReplyTo.Ready, is InReplyTo.Error -> details
                            else -> InReplyTo.Error(reply.eventId, "Reply details unavailable")
                        }
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        log.w("Failed to load draft reply preview", e)
                        InReplyTo.Error(reply.eventId, "Reply details unavailable")
                    }
                    DraftRepo.updateReplyPreview(key, reply, preview)
                }
            }
        }

        baseRoom.onEach { room ->
            room?.subscribeToSync()
        }
            .flowOn(Dispatchers.IO)
            .launchIn(viewModelScope)
        joinedRoom.onEach { room ->
            room?.updateMembers()
        }
            .flowOn(Dispatchers.IO)
            .launchIn(viewModelScope)

        timelineController.flatMapLatest { it?.isLive() ?: flowOf(null) }.onEach { isLive ->
            log.d { "Timeline is live: $isLive" }
        }.launchIn(viewModelScope)

        // Base media policy
        combine(
            roomInfo.map { it?.isPublic == true },
            scPreferencesStore.settingFlow(ScPrefs.HIDE_MEDIA),
        ) { nonPublic, hideMediaRawValue ->
            val shouldOptIn = when (tryOrNull { ScPrefs.HideMediaMode.valueOf(hideMediaRawValue) }) {
                null,
                ScPrefs.HideMediaMode.NEVER -> false
                ScPrefs.HideMediaMode.PUBLIC -> nonPublic
                ScPrefs.HideMediaMode.ALWAYS -> true
            }
            if (shouldOptIn) {
                ShowMediaPolicy.OptIn()
            } else {
                ShowMediaPolicy.OptOut()
            }
        }.distinctUntilChanged().onEach {
            _mediaPolicy.value = it
        }.launchIn(viewModelScope)

        // Live read tracking
        combine(
            scPreferencesStore.combinedSettingFlow { lookup ->
                Pair(
                    ScPrefs.AUTO_MARK_AS_READ_TRIGGER.safeLookup(lookup),
                    ScPrefs.AUTO_MARK_AS_READ_READ_RECEIPT_TYPE.safeLookup(lookup),
                )
            },
            latestSeenMessage.debounce(LIVE_READ_RECEIPT_DEBOUNCE).filterNotNull(),
            roomInfo,
        ) { (triggerSetting, receiptTypeSetting), latest, info ->
            val trigger = tryOrNull { ScPrefs.AutoMarkAsReadTrigger.valueOf(triggerSetting) } ?: run {
                log.e { "Invalid setting to mark messages as read: $triggerSetting" }
                return@combine
            }
            if (trigger == ScPrefs.AutoMarkAsReadTrigger.LIVE) {
                activeTimeline.value?.let { timeline ->
                    val receiptType = getAutoReadReceiptType(receiptTypeSetting, info) ?: return@combine
                    viewModelScope.launch {
                        platformAutoDismissNotification(sessionId, roomId, listOf(latest))
                        timeline.sendReadReceipt(latest, receiptType)
                            .onFailure { log.e("Failed to send the live RR", it) }
                            .onSuccess { latestSentReadReceipt.value = latest }
                    }
                }
            }
        }.launchIn(viewModelScope)

        // Typing indicators
        var wasTyping = false
        var initialDraft = (composerState.value as? DraftValue)?.rawBody
        var lastTypingNotice = 0L
        combine(
            shouldSendTypingIndicators,
            joinedRoom,
            composerState.map {
                if (it is DraftValue) {
                    Pair(it.rawBody, it.type)
                } else {
                    Pair("", DraftType.TEXT)
                }
            }.distinctUntilChanged(),
        ) { shouldSendTypingIndicators, room, (draftBody, draftType) ->
            val isTyping = shouldSendTypingIndicators &&
                    draftType.shouldSendTypingIndicator() &&
                    draftBody.isNotEmpty() &&
                    (wasTyping || draftBody != initialDraft)
            Pair(room, isTyping)
        }.onEach { (room, isTyping) ->
            val now = System.currentTimeMillis()
            if (room != null && (wasTyping != isTyping || now - lastTypingNotice >= TYPING_NOTICE_REPEAT_INTERVAL)) {
                room.typingNotice(isTyping)
                wasTyping = isTyping
            }
        }.flowOn(Dispatchers.IO).launchIn(viewModelScope)

        // Invalidate fetched room on own membership changed
        var isFirstMembership = true
        roomInfo.filterNotNull().map { info ->
            info.currentUserMembership == CurrentUserMembership.JOINED
        }.distinctUntilChanged().onEach { joined ->
            if (joined) {
                PendingGlobalActions.onActionEcho(PendingAction.RoomJoin(sessionId, roomId))
            } else {
                PendingGlobalActions.onActionEcho(PendingAction.RoomLeave(sessionId, roomId))
            }
            if (isFirstMembership) {
                isFirstMembership = false
            } else {
                roomInvalidationFlow.update { it + 1 }
            }
        }.launchIn(viewModelScope)
        // Also, in case we don't have any roomInfo to observe, invalidate once we finished join
        combine(
            PendingGlobalActions.follow(PendingAction.RoomJoin(sessionId, roomId)),
            roomInfo,
        ) { state, info ->
            if (state == PendingActionState.AwaitingServerEcho && info == null) {
                roomInvalidationFlow.update { it + 1 }
            }
        }.launchIn(viewModelScope)
    }

    override fun verifyDestination(destination: Destination): Boolean {
        return destination is Destination.Conversation && destination.sessionId == sessionId && destination.roomId == roomId
    }

    suspend fun paginateForward(): Result<Boolean>? = viewModelScope.async(Dispatchers.IO) {
        log.d("Request forward pagination")
        timelineController.value?.paginate(Timeline.PaginationDirection.FORWARDS)
            ?.onFailure { log.w("Cannot paginate forwards") }
            ?.onSuccess { log.d("Paginated forwards") }
    }.await()

    suspend fun paginateBackward(): Result<Boolean>? = viewModelScope.async(Dispatchers.IO) {
        log.d("Request backward pagination")
        timelineController.value?.paginate(Timeline.PaginationDirection.BACKWARDS)
            ?.onFailure { log.w("Cannot paginate backwards") }
            ?.onSuccess { log.d("Paginated backwards") }
    }.await()

    override val roomActionProvider = RoomActionProvider(
        sessionId = sessionId,
        roomId = roomId,
        alias = alias,
        joinServerNames = joinServerNames,
        isInvite = false,
        peekClient = { clientFlow.value },
        peekRoom = { baseRoom.value },
    )

    @OptIn(ExperimentalAtomicApi::class)
    private val conversationActionProvider = object : KeyboardActionProvider<Action.Conversation> {
        override fun getPossibleActions() = Action.Conversation.entries.toSet()
        override fun ensureActionType(action: Action) = action as? Action.Conversation

        override fun handleNavigationModeEvent(context: ActionContext, key: KeyTrigger): ActionResult {
            val keyConfig = context.keybindingConfig ?: return ActionResult.NoMatch
            return keyConfig.conversation.execute(context, key, ::handleAction)
        }

        override fun handleAction(
            context: ActionContext,
            action: Action.Conversation,
            args: List<String>
        ): ActionResult = context.run {
            when (action) {
                Action.Conversation.FocusComposer -> {
                    !forceShowComposer.getAndUpdate { true }
                    focusByRole(FocusRole.MESSAGE_COMPOSER)
                    ActionResult.Success()
                }

                Action.Conversation.HideComposerIfEmpty -> {
                    draftKey ?: return@run ActionResult.Inapplicable
                    val draftValue = composerState.value as? DraftValue
                    if (draftValue == null) {
                        forceShowComposer.getAndUpdate { false }.orActionInapplicable()
                    } else if (draftValue.textContent.text.isNotEmpty() || !draftValue.isEmpty()) {
                        ActionResult.Inapplicable
                    } else {
                        // Clear draft state (replies etc.) if empty too
                        val newAux = DraftAuxState()
                        var changed = false
                        DraftRepo.update(draftKey) {
                            changed = it != newAux
                            newAux
                        }
                        (forceShowComposer.getAndUpdate { false } || changed).orActionInapplicable()
                    }
                }

                Action.Conversation.ClearComposer -> {
                    val clearResult = clearComposer()
                    if (clearResult is ActionResult.Inapplicable) {
                        forceShowComposer.getAndUpdate { false }.orActionInapplicable()
                    } else {
                        forceShowComposer.value = false
                        clearResult
                    }
                }

                Action.Conversation.ComposeMessage -> {
                    updateDraftAndFocus {
                        it.copy(type = DraftType.TEXT, editEventId = null, initialBody = "", attachment = null)
                    }
                }

                Action.Conversation.ComposeNotice -> {
                    updateDraftAndFocus {
                        it.copy(type = DraftType.NOTICE, editEventId = null, initialBody = "", attachment = null)
                    }
                }

                Action.Conversation.ComposeEmote -> {
                    updateDraftAndFocus {
                        it.copy(type = DraftType.EMOTE, editEventId = null, initialBody = "", attachment = null)
                    }
                }

                Action.Conversation.ComposeSticker -> {
                    updateDraftAndFocus {
                        it.copy(type = DraftType.STICKER, editEventId = null, initialBody = "", attachment = null)
                    }
                }

                Action.Conversation.ComposeCustomEvent -> {
                    val eventType = args.firstOrNull().orActionValidationError()
                    val auxResult = updateDraftAndFocus {
                        it.copy(
                            type = DraftType.CUSTOM_EVENT,
                            customEventType = eventType,
                            editEventId = null,
                            initialBody = "",
                            attachment = null
                        )
                    }
                    if (auxResult is ActionResult.Success) {
                        prepareJsonTextContent()
                    }
                    auxResult
                }

                Action.Conversation.ComposeCustomStateEvent -> {
                    draftKey ?: return@run ActionResult.Inapplicable
                    val eventType = args.firstOrNull().orActionValidationError()
                    val stateKey = args.getOrNull(1)
                    val room = joinedRoom.value ?: return@run ActionResult.Failure("Room not ready")
                    publishMessage(
                        AppMessage(
                            message = Res.string.command_fetching_state.toStringHolder(),
                            uniqueId = "fetchState",
                            autoDismissDuration = null,
                        )
                    )
                    launchActionAsync(
                        "composeCustomStateEvent",
                        viewModelScope,
                        Dispatchers.IO,
                        "fetchState",
                    ) {
                        val initialStateRaw = room.getRawState(eventType, stateKey ?: "")
                            .onFailure { log.w("Failed to fetch state", it) }
                            .getOrNull()
                        val initialState = initialStateRaw?.let {
                            try {
                                val state = PrettyJson.parseToJsonElement(initialStateRaw)
                                PrettyJson.encodeToString(state.jsonObject["content"])
                            } catch (e: Exception) {
                                log.e("Failed to parse state", e)
                                null
                            }
                        }
                        dismissMessage("fetchState")
                        val auxResult = updateDraftAndFocus {
                            it.copy(
                                type = DraftType.CUSTOM_STATE_EVENT,
                                customEventType = eventType,
                                stateKey = stateKey,
                                editEventId = null,
                                initialBody = initialState ?: "",
                                attachment = null
                            )
                        }
                        if (auxResult is ActionResult.Success) {
                            initialState?.let {
                                prepareJsonTextContent(it)
                            } ?: prepareJsonTextContent()
                        }
                        auxResult
                    }
                }

                Action.Conversation.ComposerSend -> sendMessage(context)

                Action.Conversation.ComposerInsertAtCursor -> {
                    draftKey ?: return@run ActionResult.Inapplicable
                    if (DraftRepo.isSendInProgress(draftKey) || composerState.value !is DraftValue) {
                        return@run ActionResult.Inapplicable
                    }
                    if (args[0].isEmpty()) {
                        ActionResult.Inapplicable
                    } else {
                        DraftRepo.ensureDraftState(draftKey).textFieldState.insertAtCursor(args[0])
                        ActionResult.Success()
                    }
                }

                Action.Conversation.ComposerCopySelection -> {
                    draftKey ?: return@run ActionResult.Inapplicable
                    if (composerState.value !is DraftValue) return@run ActionResult.Inapplicable
                    val selected = DraftRepo.ensureDraftState(draftKey).textFieldState.selectedContent()
                        ?: return@run ActionResult.Inapplicable
                    copyToClipboard(
                        selected.text,
                        Res.string.command_copy_name_message_content.toStringHolder(),
                        clipEntry = composerClipEntry(selected),
                        silent = true,
                    )
                }

                Action.Conversation.ComposerPasteText -> {
                    draftKey ?: return@run ActionResult.Inapplicable
                    if (DraftRepo.isSendInProgress(draftKey) || composerState.value !is DraftValue) {
                        return@run ActionResult.Inapplicable
                    }
                    launchActionAsync("composerPasteText", viewModelScope) {
                        val clip = getClipboardEntry() ?: return@launchActionAsync ActionResult.Inapplicable
                        val draft = composerState.value as? DraftValue ?: return@launchActionAsync ActionResult.Inapplicable
                        if (DraftRepo.isSendInProgress(draftKey)) return@launchActionAsync ActionResult.Inapplicable
                        val field = DraftRepo.ensureDraftState(draftKey).textFieldState
                        val format = draft.formatOverride ?: preferredComposerFormat.value
                        val formatted = if (format == ComposerFormat.MARKDOWN) {
                            val parser = MatrixMarkdownParser(roomMarkdownFeatures.value, MessageFormatDefaults.composerParseStyle)
                            clip.readComposerContent(parser, allowRoomMention = canPingRoom.value)?.takeIf { it.text.isNotEmpty() }
                        } else {
                            null
                        }
                        if (formatted != null) {
                            field.insertContent(formatted)
                        } else {
                            val html = if (format == ComposerFormat.HTML) clip.readClipboardHtml() else null
                            val text = html ?: clip.readClipboardText()?.takeUnless(String::isBlank)
                                ?: return@launchActionAsync ActionResult.Inapplicable
                            field.insertAtCursor(text)
                        }
                        ActionResult.Success()
                    }
                }

                Action.Conversation.ComposerPasteAttachment -> {
                    draftKey ?: return@run ActionResult.Inapplicable
                    if (DraftRepo.isSendInProgress(draftKey) || composerState.value !is DraftValue) {
                        return@run ActionResult.Inapplicable
                    }
                    val clip = platformGetClipboardEntry(platformContext)
                    val files = clip?.readClipboardFiles().orEmpty()
                    when {
                        files.size > 1 -> ActionResult.Inapplicable
                        files.size == 1 -> addAttachmentAsync {
                            loadAttachmentFileIntoComposer(files[0])
                        }
                        clip != null && clip.hasClipboardAttachment() -> pasteAttachment(this, clip::readClipboardAttachment)
                        else -> ActionResult.Inapplicable
                    }
                }

                Action.Conversation.ComposerAddAttachment -> launchAttachmentPicker(this)

                Action.Conversation.ComposerSuggestionFocusNext -> cycleComposerSuggestions(1)

                Action.Conversation.ComposerSuggestionFocusPrevious -> cycleComposerSuggestions(-1)

                Action.Conversation.ComposerSuggestionApplySelected -> {
                    val suggestion =
                        composerSuggestions.value.selectedSuggestion ?: return@run ActionResult.Inapplicable
                    onConfirmSuggestion(suggestion).orActionInapplicable()
                }

                Action.Conversation.JumpToOwnReadReceipt -> jumpToMessage(
                    action.name,
                    StringResourceHolder(Res.string.command_event_name_own_read_receipt),
                ) {
                    activeTimeline.value?.latestUserReceiptEventId(sessionId.value)?.let(::EventId)
                }

                Action.Conversation.JumpToFullyRead -> jumpToMessage(
                    action.name,
                    StringResourceHolder(Res.string.command_event_name_fully_read_marker),
                ) {
                    refetchFullyRead(awaitingRender = true)?.let {
                        it.renderedEvent ?: it.readMarker
                    }
                }

                Action.Conversation.JumpToBottom -> jumpToBottom()

                Action.Conversation.JumpToEventId -> {
                    val eventId = EventId(args.firstOrNull().orActionValidationError())
                    val clearSearch = isSearchActive()
                    if (clearSearch) {
                        context.clearSearch()
                    }
                    jumpToMessage(
                        actionName = action.name,
                        eventName = Res.string.command_copy_name_event_id.toStringHolder(),
                    ) {
                        if (clearSearch) {
                            timelineItemsState.first { it?.query.isNullOrBlank() }
                        }
                        eventId
                    }
                }

                Action.Conversation.MarkTimelineRead -> {
                    val timeline = activeTimeline.value ?: return@run ActionResult.Failure("Timeline not ready")
                    launchActionAsync(
                        "markTimelineRead",
                        GlobalActionsScope,
                        Dispatchers.IO
                    ) {
                        platformDismissNotification(sessionId, roomId)
                        timeline.markAsRead(ReceiptType.READ).toActionResult()
                    }
                }

                Action.Conversation.MarkTimelineReadPrivate -> {
                    val timeline = activeTimeline.value ?: return@run ActionResult.Failure("Timeline not ready")
                    launchActionAsync(
                        "markTimelineReadPrivate",
                        GlobalActionsScope,
                        Dispatchers.IO
                    ) {
                        platformDismissNotification(sessionId, roomId)
                        timeline.markAsRead(ReceiptType.READ_PRIVATE).toActionResult()
                    }
                }

                Action.Conversation.MarkTimelineFullyRead -> {
                    if (threadId.value != null) return@run ActionResult.Inapplicable
                    val timeline = activeTimeline.value ?: return@run ActionResult.Failure("Timeline not ready")
                    launchActionAsync(
                        "markTimelineFullyRead",
                        GlobalActionsScope,
                        Dispatchers.IO
                    ) {
                        platformDismissNotification(sessionId, roomId)
                        timeline.markAsRead(ReceiptType.FULLY_READ).toActionResult().also {
                            if (it is ActionResult.Success) {
                                _cachedFullyRead.value = null
                            }
                        }
                    }
                }

                Action.Conversation.InviteOrKickUser -> { // TODO drop once we have scripting support or something?
                    val room = joinedRoom.value ?: return@run ActionResult.Failure("Room not ready")
                    val userId = UserId(args.firstOrNull().orActionValidationError())
                    val reason = if (args.size > 1) {
                        args.subList(1, args.size).joinToString().takeIf(String::isNotBlank)
                    } else {
                        null
                    }
                    launchActionAsync(
                        "inviteOrKickUser",
                        GlobalActionsScope,
                        Dispatchers.IO,
                        notifyProcessing = true,
                        appMessageId = "inviteOrKickUser",
                    ) {
                        when (roomMembersById.value[userId]?.membership) {
                            null,
                            RoomMembershipState.KNOCK,
                            RoomMembershipState.LEAVE -> room.inviteUserById(userId).toActionResult()
                            RoomMembershipState.INVITE,
                            RoomMembershipState.JOIN -> room.kickUser(userId, reason).toActionResult()
                            RoomMembershipState.BAN -> room.unbanUser(userId, reason).toActionResult()
                        }

                    }
                }

                Action.Conversation.CopyLoadedTimeline,
                Action.Conversation.ViewLoadedTimeline -> {
                    val events = rawTimelineItems.value ?: return@run ActionResult.Failure("Timeline not ready")
                    val eventSources = events.mapNotNull { item ->
                        (item as? MatrixTimelineItem.Event)
                            ?.event
                            ?.timelineItemDebugInfoProvider()
                            ?.originalJson
                            ?.let { runCatching { PrettyJson.parseToJsonElement(it) }.getOrNull() }
                    }
                    if (eventSources.isEmpty()) {
                        return@run ActionResult.Inapplicable
                    }
                    val content = PrettyJson.encodeToString(JsonArray(eventSources))
                    if (action == Action.Conversation.CopyLoadedTimeline) {
                        context.copyToClipboard(
                            content,
                            Res.string.command_copy_name_loaded_timeline.toStringHolder(),
                        )
                    } else {
                        context.viewInExternalApp(content, ".json")
                    }
                }

                Action.Conversation.CloseConversationBypassingReadTracking -> {
                    bypassMarkReadOnRoomClose.store(true)
                    context.closeDestination().orActionInapplicable()
                }
                Action.Conversation.RevealAllMedia -> {
                    var changed = false
                    _mediaPolicy.update { previous ->
                        ShowMediaPolicy.OptOut().also {
                            changed = it != previous
                        }
                    }
                    if (changed) {
                        ActionResult.Success()
                    } else {
                        ActionResult.Inapplicable
                    }
                }
                Action.Conversation.HideAllMedia -> {
                    var changed = false
                    _mediaPolicy.update { previous ->
                        ShowMediaPolicy.OptIn().also {
                            changed = it != previous
                        }
                    }
                    if (changed) {
                        ActionResult.Success()
                    } else {
                        ActionResult.Inapplicable
                    }
                }
                Action.Conversation.ToggleRevealAllMedia -> {
                    _mediaPolicy.update {
                        when (it) {
                            is ShowMediaPolicy.OptIn -> ShowMediaPolicy.OptOut()
                            is ShowMediaPolicy.OptOut -> ShowMediaPolicy.OptIn()
                        }
                    }
                    ActionResult.Success()
                }
            }
        }
    }

    private fun ActionContext.addAttachmentAsync(
        actionName: String = "addAttachment",
        appMessageId: String? = actionName,
        block: suspend () -> ActionResult,
    ): ActionResult {
        draftKey ?: return ActionResult.Inapplicable
        return launchActionAsync(
            actionName = actionName,
            scope = viewModelScope,
            appMessageId = appMessageId,
            context = Dispatchers.IO,
        ) {
            if (!DraftRepo.tryBeginLoadAttachmentAsync(draftKey)) {
                return@launchActionAsync ActionResult.Inapplicable
            }
            try {
                block()
            } finally {
                DraftRepo.clearLoadAttachmentInProgress(draftKey)
            }
        }
    }

    private fun ActionContext.updateDraftAndFocus(transform: (DraftAuxState) -> DraftAuxState): ActionResult {
        draftKey ?: return ActionResult.Inapplicable
        forceShowComposer.value = true
        val updated = DraftRepo.update(draftKey, transform = transform)
        val focusResult = focusByRoleUnlessAlreadyFocused(FocusRole.MESSAGE_COMPOSER)
        return if (updated) {
            ActionResult.Success()
        } else {
            focusResult
        }
    }

    private fun ActionContext.replaceDraftAndFocus(state: DraftStateWrapper): ActionResult {
        draftKey ?: return ActionResult.Inapplicable
        forceShowComposer.value = true
        val updated = DraftRepo.replace(draftKey, state)
        val focusResult = focusByRoleUnlessAlreadyFocused(FocusRole.MESSAGE_COMPOSER)
        return if (updated) {
            ActionResult.Success()
        } else {
            focusResult
        }
    }

    private fun prepareJsonTextContent(initial: String = "{\n\n}"): Boolean {
        draftKey ?: return false
        var changedText = false
        DraftRepo.ensureDraftState(draftKey).textFieldState.edit {
            if (length == 0) {
                insert(0, initial)
                changedText = true
                selection = TextRange((initial.length - 2).coerceAtLeast(0))
            }
        }
        return changedText
    }

    val actionProvider = FlatMergedKeyboardActionProvider(
        listOf(conversationActionProvider, roomActionProvider)
    )

    private fun cycleComposerSuggestions(direction: Int): ActionResult {
        val state = composerSuggestions.value
        if (state.suggestions.isEmpty()) {
            return ActionResult.Inapplicable
        }
        val currentSuggestionIndex = if (state.selectedSuggestion == null) {
            -1
        } else {
            state.suggestions.indexOf(state.selectedSuggestion)
        }
        // + 1 allows clearing selection again on cycle completed
        val nextIndex = (currentSuggestionIndex + direction).mod(state.suggestions.size + 1)
        val nextSuggestion = state.suggestions.getOrNull(nextIndex)
        composerSuggestionsProvider.currentSelection.value = nextSuggestion
        return ActionResult.Success()
    }

    override fun pasteAttachment(context: ActionContext, read: () -> ClipboardAttachment?) = context.addAttachmentAsync {
        val attachment = read() ?: return@addAttachmentAsync ActionResult.Inapplicable
        loadAttachmentFileIntoComposer(attachment.file, attachment.mimeType, isFileAppOwned = true)
    }

    override fun launchAttachmentPicker(context: ActionContext) = context.addAttachmentAsync(
        "attachmentPicker",
    ) {
        val fileResult = FilePicker.requestFilePicker(
            getString(Res.string.action_add_attachment),
            context.windowId,
        )
        if (fileResult.isFailure) {
            return@addAttachmentAsync fileResult.toActionResult()
        }
        val selectedFile = fileResult.getOrNull()
        return@addAttachmentAsync try {
            if (selectedFile != null) {
                loadAttachmentFileIntoComposer(
                    file = selectedFile.file,
                    mimeType = selectedFile.mimeType,
                    isFileAppOwned = selectedFile.isAppOwned,
                )
            } else {
                log.d("Attachment selection cancelled")
                ActionResult.Success()
            }
        } catch (t: Throwable) {
            log.e("Failed to open native file picker", t)
            ActionResult.Failure("Failed to open native file picker")
        }
    }

    private suspend fun loadAttachmentFileIntoComposer(
        file: File,
        mimeType: String? = null,
        isFileAppOwned: Boolean = false,
    ): ActionResult {
        var attached = false
        try {
            return withContext(Dispatchers.IO) {
                draftKey ?: return@withContext ActionResult.Inapplicable
                val attachment = buildAttachmentForFile(file, mimeType, isFileAppOwned)
                    ?: return@withContext ActionResult.Failure("File does not exist: ${file.absolutePath}")
                ensureActive()
                attached = DraftRepo.update(draftKey) {
                    it.copy(
                        attachment = attachment,
                        type = DraftType.ATTACHMENT,
                        editEventId = null,
                    )
                }
                attached.orActionInapplicable()
            }
        } finally {
            if (isFileAppOwned && !attached) {
                file.parentFile?.deleteRecursively()
            }
        }
    }

    private fun ActionContext.jumpToMessage(
        actionName: String,
        eventName: ComposableStringHolder?,
        appMessageId: String? = "jumpTo",
        getEventId: suspend () -> EventId?,
    ): ActionResult = launchActionAsync(
        actionName,
        viewModelScope,
        Dispatchers.IO,
        appMessageId,
    ) {
        if (appMessageId != null && eventName != null) {
            publishMessage(
                AppMessage(
                    StringResourceHolder(Res.string.command_loading_event, eventName),
                    uniqueId = appMessageId,
                    autoDismissDuration = null,
                )
            )
        }
        getEventId()?.let { eventId ->
            if (appMessageId != null && eventName != null) {
                publishMessage(
                    AppMessage(
                        StringResourceHolder(Res.string.command_loading_timeline_at, eventName),
                        uniqueId = appMessageId,
                        autoDismissDuration = null,
                    )
                )
            }
            focusOnEvent(eventId).toActionResult().also {
                appMessageId?.let(::dismissMessage)
            }
        } ?: ActionResult.Failure("Could not find ${eventName?.renderSuspend() ?: "jump target"}")
    }

    private fun ActionContext.redactWithConfirmation(
        eventOrTransactionId: EventOrTransactionId,
        isOwn: Boolean,
        senderName: String,
        isMessage: Boolean,
        redactReason: String? = null,
    ): ActionResult {
        val timeline = activeTimeline.value ?: return ActionResult.Failure("Timeline not ready")
        val message = when {
            isOwn -> if (isMessage) {
                Res.string.action_redact_message_prompt.toStringHolder()
            } else {
                Res.string.action_redact_event_prompt.toStringHolder()
            }
            else -> if (isMessage) {
                StringResourceHolder(Res.string.action_redact_message_by_sender_prompt, senderName.toStringHolder())
            } else {
                StringResourceHolder(Res.string.action_redact_event_by_sender_prompt, senderName.toStringHolder())
            }
        }
        _highlightedActionEventId.value = eventOrTransactionId
        return withCriticalActionConfirmation(
            prompt = message,
            confirmText = StringResourceHolder(Res.string.action_redact),
            onDismiss = {
                _highlightedActionEventId.update { it.takeIf { it != eventOrTransactionId } }
            }
        ) {
            launchActionAsync(
                "redact",
                GlobalActionsScope,
                notifyProcessing = true,
                appMessageId = ConfirmActionAppMessage.MESSAGE_ID,
            ) {
                timeline.redactEvent(eventOrTransactionId, reason = redactReason).toActionResult().also {
                    _highlightedActionEventId.update { it.takeIf { it != eventOrTransactionId } }
                }
            }
        }
    }

    suspend fun focusOnEvent(
        eventId: EventId,
        controller: ScTimelineController? = timelineController.value,
    ): Result<EventFocusResult> {
        controller ?: run {
            log.e("No timeline controller to execute action")
            return Result.failure(RuntimeException("No TimelineController available"))
        }
        val timelineItems = timelineItemsState.value?.items
        if (timelineItems != null) {
            if (timelineItems.any { item -> (item.item as? MatrixTimelineItem.Event)?.eventId == eventId }) {
                log.d { "Skip rebuilding timeline, focus item is already in current timeline" }
                _hasSeenUnreadLine.value = false
                _targetEvent.update {
                    EventJumpTarget.Event(eventId).navigateFrom(it)
                }
                return Result.success(EventFocusResult.FocusedOnLive) // TODO the other variant would be threaded??
            }
        }
        return controller.focusOnEvent(
            eventId,
            threadId.value,
            timelineFilterSettings.value,
        )
            .onFailure { log.e("Failed to focus on event $eventId", it) }
            .onSuccess {
                _hasSeenUnreadLine.value = false
                _targetEvent.update {
                    EventJumpTarget.Event(eventId).navigateFrom(it)
                }
            }
    }

    private fun jumpToBottom(): ActionResult {
        timelineController.value?.focusOnLive() ?: run {
            log.e("Could not find timeline controller")
            return ActionResult.Failure("Timeline not ready")
        }
        _targetEvent.update {
            EventJumpTarget.Index(0).navigateFrom(it)
        }
        return ActionResult.Success()
    }

    private fun ActionContext.markEventAsRead(eventId: EventId, receiptType: ReceiptType): ActionResult {
        if (receiptType == ReceiptType.FULLY_READ && threadId.value != null) return ActionResult.Inapplicable
        val timeline = timelineController.value ?: return ActionResult.Failure("Timeline not ready")
        return launchActionAsync("MarkEventAsRead", viewModelScope, Dispatchers.IO) {
            var result: ActionResult? = null
            timeline.invokeOnCurrentTimeline {
                platformAutoDismissNotification(sessionId, roomId, listOf(eventId))
                if (mode is Timeline.Mode.Thread) _cachedFullyRead.value = FullyReadEventState(eventId)
                result = forceSendReadReceipt(eventId, receiptType)
                    .onFailure {
                        log.e("Failed to send read receipt $receiptType", it)
                    }
                    .toActionResult()
            }
            result ?: ActionResult.Failure("Failed to send $receiptType")
        }
    }

    private fun ActionContext.markEventAsPinned(eventId: EventId, pin: Boolean): ActionResult {
        val timeline = timelineController.value ?: return ActionResult.Failure("Timeline not ready")
        return launchActionAsync("MarkEventAsPinned/$eventId", viewModelScope, Dispatchers.IO) {
            var result: ActionResult? = null
            timeline.invokeOnCurrentTimeline {
                result = if (pin) {
                    pinEvent(eventId)
                } else {
                    unpinEvent(eventId)
                }.onFailure {
                    log.e("Failed to set pin status", it)
                }.toActionResult()
            }
            result ?: ActionResult.Failure("Failed to set pin status")
        }
    }

    fun getKeyboardActionProviderForEvent(
        event: EventTimelineItem,
        messageMetadata: MessageMetadata?,
        formatInteractionState: MatrixFormatInteractionState?,
        senderMembership: RoomMembershipState?,
    ) = FlatMergedKeyboardActionProvider(
        listOf(
            getEventKeyboardActionProviderForEvent(event, messageMetadata, formatInteractionState),
            UserActionProvider(sessionId, event.sender, roomId, senderMembership)
        )
    )

    private fun getEventKeyboardActionProviderForEvent(
        event: EventTimelineItem,
        messageMetadata: MessageMetadata?,
        formatInteractionState: MatrixFormatInteractionState?,
    ): KeyboardActionProvider<Action.Event> {
        val eventId = event.eventId
        val eventOrTransactionId = tryOrNull {
            EventOrTransactionId.from(event.eventId, event.transactionId)
        }
        return object : KeyboardActionProvider<Action.Event> {
            override fun getPossibleActions() = Action.Event.entries.toSet().let {
                val content = event.content
                if (content !is MessageContent) {
                    it - setOfNotNull(
                        Action.Event.JumpToRepliedTo,
                        Action.Event.CopyContent,
                        Action.Event.CopyFormattedBody,
                        Action.Event.CopyContentLink,
                        Action.Event.OpenContentLinks,
                        Action.Event.PromptOpenContentLink,
                        Action.Event.JumpToRepliedTo,
                    )
                } else if (content.inReplyTo == null) {
                    it - Action.Event.JumpToRepliedTo
                } else {
                    it
                }
            }.let {
                if (!event.isOwn) {
                    it - setOf(
                        Action.Event.ComposeEdit,
                    )
                } else {
                    it
                }
            }.let {
                if ((event.content as? MessageContent)?.isEdited != true) {
                    it - setOf(
                        Action.Event.CopyEditedEventSource,
                        Action.Event.ViewEditedEventSource,
                    )
                } else {
                    it
                }
            }.let {
                if (event.localSendState !is LocalEventSendState.Failed) {
                    it - setOf(Action.Event.RetrySend)
                } else {
                    it
                }
            }.let {
                if (formatInteractionState?.expandableItems.isNullOrEmpty()) {
                    it - setOf(
                        Action.Event.ExpandDetails,
                        Action.Event.CollapseDetails,
                        Action.Event.ToggleDetails,
                    )
                } else {
                    when (formatInteractionState.expandedItems.value.size) {
                        0 -> it - setOf(Action.Event.CollapseDetails)
                        formatInteractionState.expandableItems.size -> it - setOf(Action.Event.ExpandDetails)
                        else -> it
                    }
                }
            }.let {
                if (eventId == null || (event.content as? MessageContent)?.type?.shouldApplyMediaPolicy() != true) {
                    it - setOf(
                        Action.Event.RevealMedia,
                        Action.Event.HideMedia,
                        Action.Event.ToggleMedia,
                    )
                } else {
                    it
                }
            }.let {
                if (eventId == null) {
                    it - setOf(Action.Event.Pin, Action.Event.Unpin)
                } else if (roomInfo.value?.pinnedEventIds?.contains(eventId) == true) {
                    it - Action.Event.Pin
                } else {
                    it - Action.Event.Unpin
                }
            }.let {
                val content = event.content
                if (content !is PollContent || content.endTime != null) {
                    it - setOf(
                        Action.Event.TogglePollVote,
                        Action.Event.AddPollVote,
                        Action.Event.RemovePollVote,
                        Action.Event.TogglePollVoteByIndex,
                        Action.Event.AddPollVoteByIndex,
                        Action.Event.RemovePollVoteByIndex,
                        Action.Event.PollEnd,
                    )
                } else {
                    it
                }
            }.let {
                if (event.eventId == null || (event.content as? MessageContent)?.type?.isForwardable() != true) {
                    it - Action.Event.ForwardMessage
                } else {
                    it
                }
            }.let {
                if (event.content.isStateEvent()) {
                    it - Action.Event.LoadEventSourceIntoComposer
                } else {
                    it
                }
            }
            override fun ensureActionType(action: Action) = action as? Action.Event

            override fun handleNavigationModeEvent(context: ActionContext, key: KeyTrigger): ActionResult {
                val keyConfig = context.keybindingConfig ?: return ActionResult.NoMatch
                return keyConfig.event.execute(context, key, ::handleAction)
            }

            override fun handleAction(
                context: ActionContext,
                action: Action.Event,
                args: List<String>
            ): ActionResult = context.run {
                when (action) {
                    Action.Event.MarkEventRead -> eventId?.let {
                        markEventAsRead(eventId, ReceiptType.READ)
                    } ?: ActionResult.Inapplicable
                    Action.Event.MarkEventReadPrivate -> eventId?.let {
                        markEventAsRead(eventId, ReceiptType.READ_PRIVATE)
                    } ?: ActionResult.Inapplicable
                    Action.Event.MarkEventFullyRead -> eventId?.let {
                        markEventAsRead(eventId, ReceiptType.FULLY_READ).also {
                            if (it is ActionResult.Success) {
                                _cachedFullyRead.value = FullyReadEventState(eventId)
                            }
                        }
                    } ?: ActionResult.Inapplicable

                    Action.Event.ComposeReply -> eventId?.let {
                        val inReplyTo = InReplyTo.Ready(
                            eventId = eventId,
                            content = event.content,
                            senderId = event.sender,
                            senderProfile = event.senderProfile,
                        )
                        updateDraftAndFocus {
                            it.copy(
                                inReplyTo = inReplyTo,
                                type = it.type.takeIf { it != DraftType.REACTION } ?: DraftType.TEXT,
                            )
                        }
                    } ?: ActionResult.Inapplicable

                    Action.Event.ComposeEdit -> eventOrTransactionId?.let {
                        if (!event.isOwn || draftKey == null) {
                            return@let ActionResult.Inapplicable
                        }
                        val eventContent = event.content
                        if (eventContent is MessageContent) {
                            val draftState = when (val messageType = eventContent.type) {
                                is TextLikeMessageType -> createEditDraftState(
                                    editEventId = eventOrTransactionId,
                                    body = messageType.body,
                                    formattedBody = messageType.formatted,
                                    type = DraftType.EDIT,
                                    hasRoomMention = eventContent.isRoomMention == true,
                                )

                                is MessageTypeWithAttachment -> createEditDraftState(
                                    editEventId = eventOrTransactionId,
                                    body = messageType.caption ?: "",
                                    formattedBody = messageType.formattedCaption,
                                    type = DraftType.EDIT_CAPTION,
                                    hasRoomMention = eventContent.isRoomMention == true,
                                )

                                is GalleryMessageType -> createEditDraftState(
                                    editEventId = eventOrTransactionId,
                                    body = messageType.body,
                                    formattedBody = messageType.formatted,
                                    type = DraftType.EDIT_CAPTION,
                                    hasRoomMention = eventContent.isRoomMention == true,
                                )

                                is LocationMessageType,
                                is OtherMessageType -> null
                            }
                            if (draftState == null) {
                                ActionResult.Inapplicable
                            } else {
                                replaceDraftAndFocus(draftState)
                            }
                        } else {
                            ActionResult.Inapplicable
                        }
                    } ?: ActionResult.Inapplicable

                    Action.Event.ComposeReaction -> eventId?.let {
                        val inReplyTo = InReplyTo.Ready(
                            eventId = eventId,
                            content = event.content,
                            senderId = event.sender,
                            senderProfile = event.senderProfile,
                        )
                        updateDraftAndFocus {
                            it.copy(
                                inReplyTo = inReplyTo,
                                type = DraftType.REACTION,
                                attachment = null,
                                editEventId = null,
                            )
                        }
                    } ?: ActionResult.Inapplicable

                    Action.Event.ForwardMessage -> {
                        val content = event.content as? MessageContent ?: return@run ActionResult.Inapplicable
                        val share = when (val type = content.type) {
                            is TextLikeMessageType -> PendingShare(
                                textContent = formattedBodyToComposerContent(
                                    body = type.body,
                                    formattedBody = type.formatted,
                                    hasRoomMention = content.isRoomMention == true,
                                ),
                                file = null,
                            )
                            is MessageTypeWithAttachment -> {
                                // Cannot forward local attachments before sent, as we'll want to re-use the mxc
                                event.eventId ?: return@run ActionResult.Inapplicable
                                buildRemoteAttachmentForMessage(type)?.let { attachment ->
                                    PendingShare(
                                        textContent = type.caption?.takeIf { it.isNotBlank() }?.let { caption ->
                                            formattedBodyToComposerContent(
                                                body = caption,
                                                formattedBody = type.formattedCaption,
                                                hasRoomMention = content.isRoomMention == true,
                                            )
                                        },
                                        file = SharedFile.Remote(attachment, sessionId),
                                    )
                                } ?: return@run ActionResult.Inapplicable
                            }
                            else -> return@run ActionResult.Inapplicable
                        }
                        IncomingShare.set(share)
                        UiState.openWindow(Destination.Inbox, false)
                        ActionResult.Success()
                    }

                    Action.Event.CopyContent -> {
                        (event.content as? MessageContent)?.let { content ->
                            val html = content.formattedBody()?.takeIf { it.format == MessageFormat.HTML }?.body
                            copyToClipboard(
                                content.body,
                                Res.string.command_copy_name_message_content.toStringHolder(),
                                clipEntry = messageClipEntry(content.body, html, roomMention = content.isRoomMention == true),
                            )
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.CopyFormattedBody -> {
                        val formattedBody = (event.content as? MessageContent)?.formattedBody()
                        formattedBody?.let {
                            copyToClipboard(it.body, Res.string.command_copy_name_formatted_message_content.toStringHolder())
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.CopyEventSource,
                    Action.Event.ViewEventSource -> {
                        event.timelineItemDebugInfoProvider().originalJson?.toPrettyJson()?.let { eventSource ->
                            if (action == Action.Event.CopyEventSource) {
                                copyToClipboard(eventSource, Res.string.command_copy_name_event_source.toStringHolder())
                            } else {
                                viewInExternalApp(eventSource, ".json")
                            }
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.CopyEditedEventSource,
                    Action.Event.ViewEditedEventSource -> {
                        event.timelineItemDebugInfoProvider().latestEditedJson?.toPrettyJson()?.let { eventSource ->
                            if (action == Action.Event.CopyEditedEventSource) {
                                copyToClipboard(eventSource, Res.string.command_copy_name_event_source.toStringHolder())
                            } else {
                                viewInExternalApp(eventSource, ".json")
                            }
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.CopyEventSourceContent -> {
                        event.timelineItemDebugInfoProvider().originalJson?.let {
                            tryOrNull {
                                PrettyJson.encodeToString(
                                    ScJson.parseToJsonElement(it).jsonObject["content"]
                                )
                            }
                        }?.let { eventContent ->
                            copyToClipboard(eventContent, Res.string.command_copy_name_event_source_content.toStringHolder())
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.LoadEventSourceIntoComposer -> {
                        if (composerState.value !is DraftValue) return@run ActionResult.Inapplicable
                        val source = event.timelineItemDebugInfoProvider().originalJson?.let {
                            tryOrNull { ScJson.parseToJsonElement(it).jsonObject }
                        } ?: return@run ActionResult.Inapplicable
                        val type = source["type"] as? JsonPrimitive ?: return@run ActionResult.Inapplicable
                        if (!type.isString || type.content.isBlank()) return@run ActionResult.Inapplicable
                        val content = source["content"] as? JsonObject ?: return@run ActionResult.Inapplicable
                        val prettyContent = tryOrNull { PrettyJson.encodeToString(content) }
                            ?: return@run ActionResult.Inapplicable
                        replaceDraftAndFocus(
                            DraftStateWrapper(
                                textFieldState = MatrixMarkdownTextFieldState(MatrixMarkdownContent(prettyContent)),
                                auxState = DraftAuxState(
                                    type = DraftType.CUSTOM_EVENT,
                                    customEventType = type.content,
                                ),
                            )
                        )
                    }

                    Action.Event.CopyRawEventSource,
                    Action.Event.ViewRawEventSource,
                    Action.Event.CopyRedactedEventSource,
                    Action.Event.ViewRedactedEventSource -> {
                        eventId?.let {
                            val room = baseRoom.value ?: return@let ActionResult.Failure("Room not ready")
                            val includeUnredactedContent = action == Action.Event.CopyRedactedEventSource ||
                                action == Action.Event.ViewRedactedEventSource
                            launchActionAsync("fetchRawEventSource", viewModelScope) {
                                room.fetchRawEvent(eventId, includeUnredactedContent).mapActionResult { source ->
                                    val eventSource = source.toPrettyJson()
                                    if (action == Action.Event.CopyRawEventSource || action == Action.Event.CopyRedactedEventSource) {
                                        copyToClipboard(eventSource, Res.string.command_copy_name_event_source.toStringHolder())
                                    } else {
                                        viewInExternalApp(eventSource, ".json")
                                    }
                                }
                            }
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.CopyEventModel,
                    Action.Event.ViewEventModel -> {
                        val content = event.toString()
                        if (action == Action.Event.CopyEventModel) {
                            copyToClipboard(content)
                        } else {
                            viewInExternalApp(content)
                        }
                    }

                    Action.Event.CopyEventId -> {
                        (eventId?.value ?: event.transactionId?.value)?.let {
                            copyToClipboard(it)
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.CopyMxc -> {
                        val url = event.mediaSource()?.safeUrl
                        if (url == null) {
                            ActionResult.Inapplicable
                        } else {
                            copyToClipboard(url, Res.string.command_copy_name_mxc.toStringHolder())
                        }
                    }

                    Action.Event.CopyContentLink -> {
                        messageMetadata?.preFormattedContent?.text?.let { content ->
                            content.getLinkAnnotations(0, content.length).firstNotNullOfOrNull {
                                it.item as? LinkAnnotation.Url
                            }?.url?.let { url ->
                                copyToClipboard(url, Res.string.command_copy_name_url.toStringHolder())
                            }
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.OpenContentLinks -> {
                        messageMetadata?.preFormattedContent?.let { content ->
                            val links = content.extractWebUrls()
                            if (links.isEmpty()) {
                                ActionResult.Inapplicable
                            } else {
                                links.forEach {
                                    openLink(it).let {
                                        if (it is ActionResult.Failure) {
                                            return@run it
                                        }
                                    }
                                }
                                ActionResult.Success()
                            }
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.PromptOpenContentLink -> {
                        messageMetadata?.preFormattedContent?.let { content ->
                            val links = content.extractAllLinksInOrder()
                            if (links.isEmpty()) {
                                ActionResult.Inapplicable
                            } else {
                                links.singleOrNull()?.let { [it, _] ->
                                    openLink(it)
                                } ?: context.focusId?.let { focusId ->
                                    context.executeAction(
                                        InteractionAction.ContextMenu(
                                            focusId = focusId,
                                            menuId = Uuid.random(),
                                            entries = links.mapIndexed { index, [url, pretty] ->
                                                ContextMenuActionEntry(
                                                    title = (pretty ?: url).toStringHolder(),
                                                    action = Action.Global.OpenLink,
                                                    actionArgs = persistentListOf(url),
                                                    keyboardShortcut = index.keyboardShortcutFromIndex(),
                                                    keyboardShortcutHighlightStrategy = KeyboardShortcutHighlightStrategy.PREPEND,
                                                )
                                            }.toPersistentList(),
                                            allowDetached = true,
                                        )
                                    ).orActionInapplicable()
                                }
                            }
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.CopyEventMatrixToLink -> {
                        eventId?.let {
                            val room = baseRoom.value ?: return@let ActionResult.Failure("Room not ready")
                            launchActionAsync(
                                "copyEventMatrixTo",
                                viewModelScope,
                            ) {
                                room.getPermalinkFor(eventId).mapActionResult {
                                    copyToClipboard(it)
                                }
                            }
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.CopyEventMatrixLink -> {
                        eventId?.let {
                            val room = baseRoom.value ?: return@let ActionResult.Failure("Room not ready")
                            launchActionAsync(
                                "copyEventMatrixLink",
                                viewModelScope,
                            ) {
                                room.getMatrixPermalinkFor(eventId).mapActionResult {
                                    copyToClipboard(it)
                                }
                            }
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.FollowMatrixLink -> {
                        val offset = args.firstOrNull()?.let {
                            it.toIntOrNull()?.takeIf { it >= 0 }.orActionValidationError()
                        } ?: 0
                        messageMetadata?.preFormattedContent?.let { content ->
                            val links = content.extractMatrixLinks()
                            if (offset >= links.size) {
                                ActionResult.Inapplicable
                            } else {
                                val link = links[offset]
                                context.launchActionAsync(
                                    "followMatrixLink",
                                    viewModelScope,
                                ) {
                                    val destinationResult = when (link) {
                                        is MatrixToLink.MessageLink -> link.toDestination(sessionId, clientFlow.value)
                                        is MatrixToLink.RoomLink -> link.toDestination(sessionId, clientFlow.value)
                                        is MatrixToLink.UserMention -> Result.success(
                                            link.toDestination(
                                                sessionId,
                                                roomId
                                            )
                                        )
                                    }
                                    val destination = destinationResult.getOrNull()
                                    if (destinationResult.isFailure || destination == null) {
                                        ActionResult.Failure(
                                            destinationResult.exceptionOrNull()?.message ?: "Failed to resolve link"
                                        )
                                    } else {
                                        // Follow same-room event links directly
                                        if (destination is Destination.Conversation) {
                                            if (destination.sessionId == sessionId
                                                && destination.roomId == roomId
                                                && (timelineParams == null || timelineParams is CreateTimelineParams.Focused && threadId.value == null)
                                            ) {
                                                when (val params = destination.timelineParams) {
                                                    is CreateTimelineParams.Focused -> {
                                                        return@launchActionAsync focusOnEvent(params.focusedEventId).toActionResult()
                                                    }
                                                    null -> {
                                                        return@launchActionAsync ActionResult.Inapplicable
                                                    }
                                                    else -> {}
                                                }
                                            }
                                        }
                                        context.destinationStateHolder?.navigate(destination)?.let {
                                            ActionResult.Success()
                                        } ?: ActionResult.Inapplicable
                                    }
                                }
                            }
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.Redact -> {
                        if (event.content is RedactedContent) {
                            return@run ActionResult.Inapplicable
                        }
                        eventOrTransactionId?.let {
                            redactWithConfirmation(
                                eventOrTransactionId = eventOrTransactionId,
                                isOwn = event.isOwn,
                                senderName = event.senderProfile.getDisambiguatedDisplayName(event.sender),
                                isMessage = event.content is MessageContent,
                            )
                        } ?: ActionResult.Inapplicable
                    }

                    Action.Event.JumpToRepliedTo -> {
                        val inReplyTo = (event.content as? MessageContent)?.inReplyTo
                            ?: (event.content as? StickerContent)?.inReplyTo
                            ?: return@run ActionResult.Inapplicable
                        jumpToMessage(
                            action.name,
                            Res.string.command_event_name_reply.toStringHolder(),
                        ) {
                            inReplyTo.eventId
                        }
                    }

                    Action.Event.JumpToRelatesTo -> {
                        val relatesTo = event.timelineItemDebugInfoProvider().originalJson?.let {
                            tryOrNull {
                                val content = Json.parseToJsonElement(it)
                                    .jsonObject["content"]?.jsonObject
                                if ((event.content as? UnknownContent)?.eventType == MessageEventType.RoomRedaction) {
                                    content?.get("redacts")?.jsonPrimitive?.contentOrNull
                                } else {
                                    content?.get("m.relates_to")?.jsonObject
                                        ?.get("event_id")?.jsonPrimitive?.contentOrNull
                                }
                            }
                        } ?: return@run ActionResult.Inapplicable
                        jumpToMessage(
                            action.name,
                            relatesTo.toStringHolder(),
                        ) {
                            EventId(relatesTo)
                        }
                    }

                    Action.Event.DownloadFile -> downloadFileAndOpenExplorer(context, event)

                    Action.Event.DownloadFileAndOpen -> downloadFileAndOpen(context, event)

                    Action.Event.ToggleReactionKey -> {
                        val reaction = args.firstOrNull().orActionValidationError()
                        eventOrTransactionId ?: return@run ActionResult.Inapplicable
                        // Can only send reactions on the original timeline we had them rendered :(
                        val timeline = relevantTimelineForEvent(eventOrTransactionId)
                            ?: activeTimeline.value
                            ?: return@run ActionResult.Failure("Timeline not ready")
                        launchActionAsync(
                            "toggleReaction",
                            viewModelScope,
                            Dispatchers.IO,
                            "toggleReaction",
                            notifyProcessing = true,
                        ) {
                            timeline.toggleReaction(reaction, eventOrTransactionId)
                            ActionResult.Success()
                        }
                    }

                    Action.Event.ToggleReactionIndex -> {
                        val index = args.firstOrNull()?.toIntOrNull().orActionValidationError()
                        val reactionToToggle = event.reactions.getOrNull(index) ?: return@run ActionResult.Inapplicable
                        eventOrTransactionId ?: return@run ActionResult.Inapplicable
                        // Can only send reactions on the original timeline we had them rendered :(
                        val timeline = relevantTimelineForEvent(eventOrTransactionId)
                            ?: activeTimeline.value
                            ?: return@run ActionResult.Failure("Timeline not ready")
                        launchActionAsync(
                            "toggleReaction",
                            viewModelScope,
                            Dispatchers.IO,
                            "toggleReaction",
                            notifyProcessing = true,
                        ) {
                            timeline.toggleReaction(reactionToToggle.key, eventOrTransactionId)
                            ActionResult.Success()
                        }
                    }

                    Action.Event.TogglePollVote,
                    Action.Event.AddPollVote,
                    Action.Event.RemovePollVote,
                    Action.Event.TogglePollVoteByIndex,
                    Action.Event.AddPollVoteByIndex,
                    Action.Event.RemovePollVoteByIndex -> {
                        val poll = event.content as? PollContent ?: return@run ActionResult.Inapplicable
                        val answerId = when (action) {
                            Action.Event.TogglePollVote,
                            Action.Event.AddPollVote,
                            Action.Event.RemovePollVote -> {
                                args.joinToString(" ")
                            }
                            Action.Event.TogglePollVoteByIndex,
                            Action.Event.AddPollVoteByIndex,
                            Action.Event.RemovePollVoteByIndex -> {
                                val index = args.firstOrNull()?.toIntOrNull().orActionValidationError()
                                val answer = poll.answers.getOrNull(index).orActionValidationError()
                                answer.id
                            }
                        }
                        if (poll.endTime != null) return@run ActionResult.Inapplicable
                        val pollStartId = eventId ?: return@run ActionResult.Inapplicable
                        when (action) {
                            Action.Event.TogglePollVoteByIndex,
                            Action.Event.TogglePollVote -> togglePollVote(context, pollStartId, poll, answerId)
                            Action.Event.AddPollVoteByIndex,
                            Action.Event.AddPollVote -> addPollVote(context, pollStartId, poll, answerId)
                            Action.Event.RemovePollVoteByIndex,
                            Action.Event.RemovePollVote -> removePollVote(context, pollStartId, poll, answerId)
                        }
                    }
                    Action.Event.PollEnd -> {
                        if (event.content !is PollContent || !event.isOwn) return@run ActionResult.Inapplicable
                        val pollStartId = eventId ?: return@run ActionResult.Inapplicable
                        val timeline = activeTimeline.value ?: return@run ActionResult.Failure("Timeline not ready")
                        val text = args.firstOrNull()
                        launchActionAsync(
                            "pollEnd/$pollStartId",
                            viewModelScope,
                            Dispatchers.IO,
                            "pollEnd/$pollStartId",
                            notifyProcessing = true
                        ) {
                            timeline.endPoll(pollStartId, text ?: getString(Res.string.hint_poll_ended)).toActionResult()
                        }
                    }

                    Action.Event.RetrySend -> {
                        val sendHandle = event.sendHandleProvider() ?: return@run ActionResult.Inapplicable
                        launchActionAsync(
                            "sendRetry",
                            viewModelScope,
                            Dispatchers.IO,
                            "sendRetry",
                            notifyProcessing = true
                        ) {
                            sendHandle.retry().toActionResult()
                        }
                    }

                    Action.Event.ExpandDetails -> {
                        formatInteractionState ?: return@run ActionResult.Inapplicable
                        if (formatInteractionState.expandableItems.isEmpty()) {
                            return@run ActionResult.Inapplicable
                        }
                        formatInteractionState.expandedItems.value = formatInteractionState.expandableItems
                        ActionResult.Success()
                    }
                    Action.Event.CollapseDetails -> {
                        formatInteractionState ?: return@run ActionResult.Inapplicable
                        if (formatInteractionState.expandableItems.isEmpty()) {
                            return@run ActionResult.Inapplicable
                        }
                        formatInteractionState.expandedItems.value = emptySet()
                        ActionResult.Success()
                    }
                    Action.Event.ToggleDetails -> {
                        formatInteractionState ?: return@run ActionResult.Inapplicable
                        if (formatInteractionState.expandableItems.isEmpty()) {
                            return@run ActionResult.Inapplicable
                        }
                        if (formatInteractionState.expandedItems.value.size < formatInteractionState.expandableItems.size) {
                            formatInteractionState.expandedItems.value = formatInteractionState.expandableItems
                        } else {
                            formatInteractionState.expandedItems.value = emptySet()
                        }
                        ActionResult.Success()
                    }
                    Action.Event.Pin -> {
                        eventId ?: return@run ActionResult.Inapplicable
                        markEventAsPinned(eventId, true)
                    }
                    Action.Event.Unpin -> {
                        eventId ?: return@run ActionResult.Inapplicable
                        markEventAsPinned(eventId, false)
                    }
                    Action.Event.RevealMedia -> {
                        eventId ?: return@run ActionResult.Inapplicable
                        if ((findEventById(eventId)?.event?.content as? MessageContent)?.type?.shouldApplyMediaPolicy() == false) {
                            return@run ActionResult.Inapplicable
                        }
                        var changed = false
                        _mediaPolicy.update { policy ->
                            policy.reveal(eventId).also {
                                changed = it != policy
                            }
                        }
                        if (changed) {
                            ActionResult.Success()
                        } else {
                            ActionResult.Inapplicable
                        }
                    }
                    Action.Event.HideMedia -> {
                        eventId ?: return@run ActionResult.Inapplicable
                        if ((findEventById(eventId)?.event?.content as? MessageContent)?.type?.shouldApplyMediaPolicy() == false) {
                            return@run ActionResult.Inapplicable
                        }
                        var changed = false
                        _mediaPolicy.update { policy ->
                            policy.hide(eventId).also {
                                changed = it != policy
                            }
                        }
                        if (changed) {
                            ActionResult.Success()
                        } else {
                            ActionResult.Inapplicable
                        }
                    }
                    Action.Event.ToggleMedia -> {
                        eventId ?: return@run ActionResult.Inapplicable
                        if ((findEventById(eventId)?.event?.content as? MessageContent)?.type?.shouldApplyMediaPolicy() == false) {
                            return@run ActionResult.Inapplicable
                        }
                        _mediaPolicy.update {
                            it.toggle(eventId)
                        }
                        ActionResult.Success()
                    }
                    Action.Event.ReportMessage -> {
                        eventId ?: return@run ActionResult.Inapplicable
                        val reason = args.firstOrNull().orActionValidationError()
                        val room = joinedRoom.value ?: return@run ActionResult.Failure("Room not ready")
                        launchActionAsync(
                            "reportMessage/$eventId",
                            viewModelScope,
                            Dispatchers.IO,
                            "reportMessage/$eventId",
                            notifyProcessing = true
                        ) {
                            context.withCriticalActionConfirmationSuspend(
                                prompt = Res.string.action_report_event_prompt.toStringHolder(),
                                confirmText = Res.string.action_report.toStringHolder(),
                                scope = GlobalActionsScope,
                                coroutineContext = Dispatchers.IO,
                                actionName = "reportMessage/$eventId",
                            ) {
                                room.reportContent(eventId, reason, blockUserId = null).toActionResult(notifySuccess = true)
                            }
                        }
                    }
                    Action.Event.FocusEvent -> {
                        eventId ?: return@run ActionResult.Inapplicable
                        val clearSearch = isSearchActive()
                        if (clearSearch) {
                            context.clearSearch()
                        }
                        jumpToMessage(action.name, null) {
                            if (clearSearch) {
                                timelineItemsState.first { it?.query.isNullOrBlank() }
                            }
                            eventId
                        }
                    }
                }
            }

            override fun impliedArguments(): List<Pair<ActionArgumentPrimitive, String>> = listOfNotNull(
                ActionArgumentPrimitive.SessionId to sessionId.value,
                ActionArgumentPrimitive.RoomId to roomId.value,
                eventId?.value?.let { ActionArgumentPrimitive.EventId to it },
                ((threadId.value ?: (event.threadInfo() as? EventThreadInfo.ThreadResponse)?.threadRootId)?.value ?: event.eventId?.value)?.let {
                    ActionArgumentPrimitive.ThreadId to it
                },
            )
        }
    }

    /**
     * Convert a [body] (and its [formattedBody], if any) into [MatrixMarkdownContent] in a way
     * that matches the composer's current preferred format, so editing or forwarding a message
     * preserves formatting and mentions.
     */
    private fun formattedBodyToComposerContent(
        body: String,
        formattedBody: FormattedBody?,
        hasRoomMention: Boolean,
        preferredFormat: ComposerFormat = preferredComposerFormat.value,
    ): MatrixMarkdownContent {
        val html = formattedBody?.takeIf { it.format == MessageFormat.HTML }?.body
        return when (preferredFormat) {
            ComposerFormat.PLAIN -> MatrixMarkdownContent(body)
            ComposerFormat.MARKDOWN -> {
                val parser = MatrixMarkdownParser(
                    roomMarkdownFeatures.value,
                    MessageFormatDefaults.composerParseStyle,
                )
                if (html != null) parser.fromHtml(html, allowRoomMention = hasRoomMention)
                else parser.fromPlainText(body, allowRoomMention = hasRoomMention)
            }
            ComposerFormat.HTML -> MatrixMarkdownContent(html ?: body)
        }
    }

    fun createEditDraftState(
        editEventId: EventOrTransactionId?,
        body: String,
        formattedBody: FormattedBody?,
        type: DraftType,
        hasRoomMention: Boolean,
        preferredFormat: ComposerFormat = preferredComposerFormat.value,
    ): DraftStateWrapper {
        val initialContent = formattedBodyToComposerContent(body, formattedBody, hasRoomMention, preferredFormat)
        return DraftStateWrapper(
            textFieldState = MatrixMarkdownTextFieldState(initialContent),
            auxState = DraftAuxState(
                type = type,
                editEventId = editEventId,
                initialBody = initialContent.text,
            ),
        )
    }

    fun toggleReaction(eventOrTransactionId: EventOrTransactionId, emoji: String): Boolean {
        // Can only send reactions on the original timeline we had them rendered :(
        val timeline = relevantTimelineForEvent(eventOrTransactionId)
            ?: activeTimeline.value
            ?: return false
        viewModelScope.launch(Dispatchers.IO) {
            timeline.toggleReaction(emoji, eventOrTransactionId)
        }
        return true
    }

    private fun ownPollSelections(poll: PollContent): Set<String> = poll.answers
        .filter { answer -> poll.votes[answer.id]?.any { it == sessionId } == true }
        .map { it.id }
        .toSet()

    private fun executePollVote(
        context: ActionContext,
        pollStartId: EventId,
        poll: PollContent,
        updateSelection: (Set<String>) -> Set<String>?,
    ): ActionResult {
        val timeline = activeTimeline.value ?: return ActionResult.Failure("Timeline not ready")
        if (poll.endTime != null) return ActionResult.Inapplicable
        val currentVotes = ownPollSelections(poll)
        val newSelections = updateSelection(currentVotes) ?: return ActionResult.Inapplicable
        if (newSelections == currentVotes) {
            return ActionResult.Inapplicable
        }
        return context.launchActionAsync(
            "pollVote/$pollStartId",
            GlobalActionsScope,
            Dispatchers.IO,
            "pollVote/$pollStartId",
        ) {
            timeline.sendPollResponse(pollStartId, newSelections.toList()).toActionResult()
        }
    }

    override fun togglePollVote(
        context: ActionContext,
        pollStartId: EventId,
        poll: PollContent,
        answerId: String,
    ) = executePollVote(
        context = context,
        pollStartId = pollStartId,
        poll = poll,
    ) { currentVotes ->
        if (poll.answers.none { it.id == answerId}) {
            return@executePollVote null
        }
        val maxSelections = poll.maxSelections.toLong()
        if (answerId in currentVotes) {
            currentVotes - answerId
        } else if (maxSelections == 1L) {
            // Single-vote: selecting a new option replaces the previous one.
            setOf(answerId)
        } else if (currentVotes.size.toLong() < maxSelections) {
            currentVotes + answerId
        } else {
            null
        }
    }

    fun addPollVote(
        context: ActionContext,
        pollStartId: EventId,
        poll: PollContent,
        answerId: String,
    ) = executePollVote(
        context = context,
        pollStartId = pollStartId,
        poll = poll,
    ) { currentVotes ->
        if (poll.answers.none { it.id == answerId}) {
            return@executePollVote null
        }
        if (answerId in currentVotes) return@executePollVote null
        val maxSelections = poll.maxSelections.toLong()
        if (maxSelections == 1L) {
            setOf(answerId)
        } else if (currentVotes.size.toLong() < maxSelections) {
            currentVotes + answerId
        } else {
            null
        }
    }

    fun removePollVote(
        context: ActionContext,
        pollStartId: EventId,
        poll: PollContent,
        answerId: String,
    ) = executePollVote(
        context = context,
        pollStartId = pollStartId,
        poll = poll,
    ) { currentVotes ->
        if (poll.answers.none { it.id == answerId}) {
            return@executePollVote null
        }
        currentVotes - answerId
    }

    fun downloadFileAndOpenExplorer(
        context: ActionContext,
        event: EventTimelineItem,
    ) = context.downloadFile(event) { file ->
        try {
            platformPersistDownload(
                context.platformContext,
                file,
                event.mediaFilename(),
                event.mediaMimetype()
            )
        } catch (t: Throwable) {
            log.e("Failed to persist downloaded file", t)
            ActionResult.Failure(t.message ?: "Failed to persist downloaded file")
        }
    }

    fun downloadFileAndOpen(
        context: ActionContext,
        event: EventTimelineItem,
    ) = context.downloadFile(event) { file ->
        try {
            platformOpenFile(context.platformContext, file, event.mediaMimetype())
        } catch (t: Throwable) {
            log.e("Failed to open file", t)
            ActionResult.Failure(t.message ?: "Failed to open file")
        }
    }

    private fun ActionContext.downloadFile(
        event: EventTimelineItem,
        onSuccess: (File) -> ActionResult,
    ): ActionResult {
        val mediaSource = event.mediaSource() ?: return ActionResult.Inapplicable
        val appMessageId = "downloadFile_${mediaSource.safeUrl}"
        return launchActionAsync(
            "downloadFile",
            viewModelScope,
            Dispatchers.IO,
            appMessageId,
        ) {
            val result = MediaDownloadRepo.requestAttachmentDownload(
                sessionId = sessionId,
                roomId = roomId,
                mediaSource = mediaSource,
                sourceTimestamp = event.timestamp,
                mimeType = event.mediaMimetype(),
                filename = event.mediaFilename(),
            )
            val file = result.getOrNull()
            if (file != null) {
                onSuccess(file).also {
                    if (it !is ActionResult.Success) {
                        return@launchActionAsync it
                    }
                }
                publishMessage(
                    AppMessage(
                        if (platformHasUserFacingFilePaths) {
                            Res.string.toast_attachment_download_path_success.toStringHolder(
                                file.path.toStringHolder()
                            )
                        } else {
                            Res.string.toast_attachment_download_success.toStringHolder()
                        },
                        uniqueId = appMessageId,
                    )
                )
            }
            result.toActionResult(notifySuccess = false)
        }
    }

    override fun onSearchType(query: String) {
        searchQuery.value = query
    }

    override fun onSearchEnter(query: String) {
        searchQuery.value = query
    }

    override fun onSearchCleared() {
        searchQuery.value = null
    }

    fun acknowledgeIdentityStateChange(context: ActionContext, change: IdentityStateChange) {
        val action: (suspend (MatrixClient) -> Result<Unit>) = when (change.identityState) {
            IdentityState.Verified,
            IdentityState.Pinned -> null
            IdentityState.PinViolation -> {{
                it.encryptionService.pinUserIdentity(change.userId)
            }}
            IdentityState.VerificationViolation -> {{
                it.encryptionService.withdrawVerification(change.userId)
            }}
        } ?: return
        context.launchActionAsync(
            "acknowledgeIdentityChange",
            GlobalActionsScope,
            Dispatchers.IO,
            "acknowledgeIdentityChange",
        ) {
            val client = clientFlow.value ?: return@launchActionAsync ActionResult.Failure("Client not ready")
            action(client).toActionResult()
        }
    }

    companion object {
        private val LIVE_READ_RECEIPT_DEBOUNCE = 1_000.milliseconds

        fun factory(
            sessionId: SessionId,
            roomId: RoomId,
            timelineParams: CreateTimelineParams?,
            alias: RoomAlias?,
            joinServerNames: List<String>?,
            preferOpenAtUnread: Boolean?,
        ) = viewModelFactory {
            initializer {
                ConversationViewModel(sessionId, roomId, timelineParams, alias, joinServerNames, preferOpenAtUnread)
            }
        }

        fun windowTitle(
            roomInfo: RoomInfo?,
            roomPreview: RoomPreviewInfo? = null,
            accountUserDisplayName: String? = null,
            roomUserDisplayName: String? = null,
            sessionId: SessionId,
            isThread: Boolean = false,
            threadRootText: String? = null,
        ): ComposableStringHolder? {
            return (roomInfo?.privateRoomName ?: roomInfo?.name ?: roomPreview?.name)?.let { roomName ->
                val title = buildString {
                    if (isThread && threadRootText != null) {
                        append(threadRootText)
                        append(" - ")
                    }
                    append(roomName)
                    if (roomInfo?.privateRoomName != null &&
                        roomInfo.name != null &&
                        roomInfo.privateRoomName != roomInfo.name) {
                        append(" (")
                        append(roomInfo.name)
                        append(")")
                    }
                    append(" - ")
                    val userName = roomUserDisplayName ?: accountUserDisplayName
                    if (userName != null) {
                        append(userName)
                        if (accountUserDisplayName != null && accountUserDisplayName != userName) {
                            append(" (")
                            append(accountUserDisplayName)
                            append(")")
                        }
                    } else {
                        append(sessionId.value)
                    }
                }.toStringHolder()
                if (isThread) {
                    Res.string.thread_in.toStringHolder(title)
                } else {
                    title
                }
            }
        }
    }
}

private fun EventTimelineItem.mediaSource() = when (val content = content) {
    is StickerContent -> content.source
    is MessageContent -> {
        (content.type as? MessageTypeWithAttachment)?.source
    }
    is ProfileChangeContent -> {
        content.avatarUrl?.let { MediaSource(it) }
    }
    else -> null
}

private fun EventTimelineItem.mediaMimetype() = when (val content = content) {
    is MessageContent -> {
        when (val type = content.type) {
            !is MessageTypeWithAttachment -> null
            is AudioMessageType -> type.info?.mimetype
            is FileMessageType -> type.info?.mimetype
            is ImageMessageType -> type.info?.mimetype
            is StickerMessageType -> type.info?.mimetype
            is VideoMessageType -> type.info?.mimetype
            is VoiceMessageType -> type.info?.mimetype
        }
    }
    else -> null
}

private fun EventTimelineItem.mediaFilename() = when (val content = content) {
    is MessageContent -> (content.type as? MessageTypeWithAttachment)?.filename
    else -> null
}
