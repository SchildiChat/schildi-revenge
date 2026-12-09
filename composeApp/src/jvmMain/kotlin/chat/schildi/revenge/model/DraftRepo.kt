package chat.schildi.revenge.model

import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.text.TextRange
import chat.schildi.lib.preferences.ComposerFormat
import chat.schildi.revenge.ScCoroutines
import chat.schildi.revenge.config.ScAppDirs
import chat.schildi.revenge.model.conversation.ConversationPermissions
import chat.schildi.revenge.store.DebouncedFileBackedStore
import co.touchlab.kermit.Logger
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState
import com.beeper.android.messageformat.markdown.MarkdownFeature
import com.beeper.android.messageformat.markdown.MatrixFormattedMessageDraft
import com.beeper.android.messageformat.markdown.MatrixInlineEntity
import com.beeper.android.messageformat.markdown.MatrixMarkdownContent
import com.beeper.android.messageformat.markdown.MatrixMarkdownParser
import io.element.android.libraries.matrix.api.core.EventId
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.ThreadId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.media.AudioInfo
import io.element.android.libraries.matrix.api.media.FileInfo
import io.element.android.libraries.matrix.api.media.ImageInfo
import io.element.android.libraries.matrix.api.media.VideoInfo
import io.element.android.libraries.matrix.api.room.IntentionalMention
import io.element.android.libraries.matrix.api.timeline.InMemoryMediaThumbnail
import io.element.android.libraries.matrix.api.timeline.item.event.EventOrTransactionId
import io.element.android.libraries.matrix.api.timeline.item.event.InReplyTo
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.collections.immutable.toPersistentMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.merge
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.flow.updateAndGet
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.SerializationException
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.json.Json
import java.io.File
import kotlin.time.Duration.Companion.seconds

data class DraftKey(
    val sessionId: SessionId,
    val roomId: RoomId,
    val threadId: ThreadId?,
)

@Serializable
enum class DraftType {
    TEXT,
    NOTICE,
    EMOTE,
    EDIT,
    EDIT_CAPTION,
    REACTION,
    STICKER,
    ATTACHMENT,
    CUSTOM_EVENT,
    CUSTOM_STATE_EVENT,
}

fun DraftType.shouldSendTypingIndicator() = when (this) {
    DraftType.TEXT,
    DraftType.EMOTE,
    DraftType.ATTACHMENT -> true
    DraftType.NOTICE,
    DraftType.EDIT,
    DraftType.EDIT_CAPTION,
    DraftType.REACTION,
    DraftType.STICKER,
    DraftType.CUSTOM_EVENT,
    DraftType.CUSTOM_STATE_EVENT -> false
}

// Whether it's *technically* possible to send empty (not whether you *should*).
fun DraftType.canSendEmpty() = when (this) {
    DraftType.TEXT,
    DraftType.NOTICE,
    DraftType.EMOTE,
    DraftType.EDIT,
    DraftType.EDIT_CAPTION -> true
    else -> false
}

fun DraftType.sendsNewTimelineMessage() = when (this) {
    DraftType.TEXT,
    DraftType.NOTICE,
    DraftType.EMOTE,
    DraftType.STICKER,
    DraftType.ATTACHMENT,
    DraftType.CUSTOM_EVENT -> true
    DraftType.REACTION,
    DraftType.EDIT,
    DraftType.EDIT_CAPTION,
    DraftType.CUSTOM_STATE_EVENT -> false
}


sealed interface Attachment {
    val file: File
    val isFileAppOwned: Boolean

    sealed interface VisualAttachment : Attachment {
        val thumbnail: InMemoryMediaThumbnail?
    }

    data class Audio(
        override val file: File,
        val audioInfo: AudioInfo,
        override val isFileAppOwned: Boolean = false,
    ) : Attachment
    data class Generic(
        override val file: File,
        val fileInfo: FileInfo,
        override val isFileAppOwned: Boolean = false,
    ) : Attachment // Not called "File" to make it less confusing with java File
    data class Image(
        override val file: File,
        override val thumbnail: InMemoryMediaThumbnail?,
        val imageInfo: ImageInfo,
        override val isFileAppOwned: Boolean = false,
    ) : VisualAttachment
    data class Video(
        override val file: File,
        override val thumbnail: InMemoryMediaThumbnail?,
        val videoInfo: VideoInfo,
        override val isFileAppOwned: Boolean = false,
    ) : VisualAttachment
}

sealed interface ComposerState {
    fun isEmpty(): Boolean

    data object ComposerLessTimeline : ComposerState {
        override fun isEmpty() = true
    }

    data object NoSendPermission : ComposerState {
        override fun isEmpty() = true
    }
}

data class DraftAuxState(
    val type: DraftType = DraftType.TEXT,
    val inReplyTo: InReplyTo? = null,
    val editEventId: EventOrTransactionId? = null, // Only for DraftType.EDIT and DraftType.EDIT_CAPTION
    val initialBody: String = "", // For edits the original message content, else empty
    val attachment: Attachment? = null, // Mandatory for DraftType.ATTACHMENT, otherwise unused
    val customEventType: String? = null, // Only for DraftType.CUSTOM_EVENT and DraftType.CUSTOM_STATE_EVENT
    val stateKey: String? = null, // Only for DraftType.CUSTOM_STATE_EVENT
)

data class DraftStateWrapper(
    val textFieldState: MatrixMarkdownTextFieldState = MatrixMarkdownTextFieldState(),
    val auxState: DraftAuxState = DraftAuxState(),
) {
    fun snapshot() = DraftValue(auxState, textFieldState.content, textFieldState.selection)
}

/**
 * Snapshot of states held by [DraftStateWrapper].
 */
data class DraftValue(
    val auxState: DraftAuxState = DraftAuxState(),
    val textContent: MatrixMarkdownContent = MatrixMarkdownContent("", emptyList()),
    val textSelection: TextRange = TextRange(0),
): ComposerState {
    val type: DraftType
        get() = auxState.type
    val inReplyTo: InReplyTo?
        get() = auxState.inReplyTo
    val editEventId: EventOrTransactionId?
        get() = auxState.editEventId
    val initialBody: String
        get() = auxState.initialBody
    val attachment: Attachment?
        get() = auxState.attachment
    val customEventType: String?
        get() = auxState.customEventType
    val stateKey: String?
        get() = auxState.stateKey

    val rawBody: String
        get() = textContent.text.trim()
    val formatOverride: ComposerFormat? = when (type) {
        DraftType.TEXT,
        DraftType.NOTICE,
        DraftType.EMOTE,
        DraftType.EDIT,
        DraftType.ATTACHMENT,
        DraftType.EDIT_CAPTION -> null
        else -> ComposerFormat.PLAIN
    }

    val fullBodyCustomEmote = (textContent.entities.singleOrNull() as? MatrixInlineEntity.InlineImage)?.takeIf {
        it.start == 0 && it.end == textContent.text.length
    }
    private val customEmoteUsage = fullBodyCustomEmote?.pack?.usage
    val isValidReaction = textContent.entities.isEmpty() ||
            (fullBodyCustomEmote != null && (customEmoteUsage.isNullOrEmpty() || "emoticon" in customEmoteUsage))
    val isValidSticker = fullBodyCustomEmote != null && (customEmoteUsage.isNullOrEmpty() || "sticker" in customEmoteUsage)

    val allowsMention = when (type) {
        DraftType.TEXT,
        DraftType.NOTICE,
        DraftType.EMOTE,
        DraftType.ATTACHMENT,
        DraftType.EDIT,
        DraftType.EDIT_CAPTION -> true
        DraftType.REACTION,
        DraftType.STICKER,
        DraftType.CUSTOM_EVENT,
        DraftType.CUSTOM_STATE_EVENT -> false
    }
    val allowsCustomEmote = when (type) {
        DraftType.TEXT,
        DraftType.NOTICE,
        DraftType.EMOTE,
        DraftType.ATTACHMENT,
        DraftType.EDIT,
        DraftType.EDIT_CAPTION,
        DraftType.REACTION -> true
        DraftType.STICKER,
        DraftType.CUSTOM_EVENT,
        DraftType.CUSTOM_STATE_EVENT -> false
    }
    val allowsImagePackImage = type == DraftType.STICKER || allowsCustomEmote

    override fun isEmpty() = attachment?.takeIf { type == DraftType.ATTACHMENT } == null &&
            (textContent.text.isBlank() || textContent.text == initialBody)
    fun canSend() = !isEmpty() && when (type) {
        DraftType.STICKER -> isValidSticker
        DraftType.REACTION -> isValidReaction
        else -> true
    }
    /** Whether an attachment can be added to the current composer state without dropping state. */
    fun canAddAttachment() = editEventId == null && type == DraftType.TEXT

    fun bodyValidationError() = when (type) {
        DraftType.CUSTOM_STATE_EVENT,
        DraftType.CUSTOM_EVENT -> {
            try {
                Json.parseToJsonElement(textContent.text)
                null
            } catch (e: SerializationException) {
                e.message
            }
        }
        else -> null
    }
}

object DraftRepo {
    private val log = Logger.withTag("DraftRepo")
    private val drafts = MutableStateFlow<ImmutableMap<DraftKey, DraftStateWrapper>>(persistentMapOf())
    private val sendInProgress = MutableStateFlow<Set<DraftKey>>(emptySet())
    private val persistenceScope = ScCoroutines.scope(Dispatchers.IO, "DraftPersistence")

    private data class PersistableComposer(
        val textFieldState: MatrixMarkdownTextFieldState,
        val type: DraftType,
        val replyTo: EventId?,
    )

    @OptIn(ExperimentalCoroutinesApi::class)
    private val persistenceChanges = drafts.map { current ->
        buildMap {
            for ((key, draft) in current) {
                val type = draft.auxState.type.persistedType() ?: continue
                put(key, PersistableComposer(draft.textFieldState, type, draft.auxState.inReplyTo?.eventId))
            }
        }
    }.distinctUntilChanged().flatMapLatest { current ->
        if (current.isEmpty()) {
            flowOf(Unit)
        } else {
            merge(*current.values.map { composer ->
                snapshotFlow { composer.textFieldState.content }.map { Unit }
            }.toTypedArray())
        }
    }

    private val store by lazy {
        DebouncedFileBackedStore(
            file = File(ScAppDirs.getUserDataDir(), "drafts.json"),
            serializer = ListSerializer(PersistedDraft.serializer()),
            saveDelay = 5.seconds,
            changes = persistenceChanges,
            snapshot = {
                snapshotFlow { drafts.value.mapNotNull { (key, draft) -> PersistedDraft.from(key, draft) } }.first()
            },
        )
    }

    fun startPersistence() {
        store.start(persistenceScope) { records ->
            val savedDrafts = records.orEmpty()
                .filter { it.text.isNotBlank() && it.type.persistedType() == it.type }
                .associate { it.key() to it.restore() }
            withContext(Dispatchers.Main) {
                drafts.update { current ->
                    (savedDrafts + current.filter { (key, draft) ->
                        key !in savedDrafts || !draft.snapshot().isEmpty()
                    }).toPersistentMap()
                }
            }
        }
    }

    internal suspend fun stopAndFlush() = store.stopAndFlush()

    internal fun updateReplyPreview(draftKey: DraftKey, expected: InReplyTo.NotLoaded, preview: InReplyTo) {
        if (preview.eventId != expected.eventId) return
        drafts.update { current ->
            val draft = current[draftKey] ?: return@update current
            if (draft.auxState.inReplyTo !== expected) return@update current
            (current + (draftKey to draft.copy(auxState = draft.auxState.copy(inReplyTo = preview)))).toPersistentMap()
        }
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    val threadsWithDrafts = drafts.flatMapLatest {
        snapshotFlow {
            it.filterValues {
                !it.snapshot().isEmpty()
            }.keys.groupBy {
                ScopedRoomKey(it.sessionId, it.roomId)
            }.mapValues {
                it.value.map { it.threadId }.toPersistentList()
            }.toPersistentMap()
        }
    }

    fun tryBeginSend(draftKey: DraftKey): Boolean {
        while (true) {
            val current = sendInProgress.value
            if (draftKey in current) return false
            if (sendInProgress.compareAndSet(current, current + draftKey)) return true
        }
    }

    fun clearSendInProgress(draftKey: DraftKey) {
        sendInProgress.update { it - draftKey }
    }

    fun update(draftKey: DraftKey, draftState: DraftAuxState) {
        val newValue = draftState.sanitized()
        drafts.update {
            if (sendInProgress.value.contains(draftKey)) {
                log.i { "Drop composer update while send is in progress" }
                return@update it
            }
            val updated = it[draftKey]?.copy(auxState = newValue) ?: DraftStateWrapper(auxState = newValue)
            (it + (draftKey to updated)).toPersistentMap()
        }
    }

    fun update(
        draftKey: DraftKey,
        transform: (DraftAuxState) -> DraftAuxState,
    ): Boolean {
        var updated = false
        drafts.update {
            if (sendInProgress.value.contains(draftKey)) {
                log.i { "Drop composer update while send is in progress" }
                return@update it
            }
            val oldWrapper = it[draftKey]
            val oldValue = oldWrapper?.auxState
            val value = transform(oldValue ?: DraftAuxState()).sanitized()
            updated = value != oldValue
            val updatedState = oldWrapper?.copy(auxState = value) ?: DraftStateWrapper(auxState = value)
            (it + (draftKey to updatedState)).toPersistentMap()
        }
        return updated
    }

    fun replace(
        draftKey: DraftKey,
        state: DraftStateWrapper,
    ): Boolean {
        var updated = false
        drafts.update { old ->
            (old + (draftKey to state)).toPersistentMap().also { new ->
                updated = old != new
            }
        }
        return updated
    }

    fun deleteDraft(draftKey: DraftKey) {
        drafts.update {
            it.minus(draftKey).toPersistentMap()
        }
    }

    fun lookupDraft(draftKey: DraftKey?) = draftKey?.let { drafts.value[draftKey] }

    fun isSendInProgress(draftKey: DraftKey) = sendInProgress.value.contains(draftKey)

    fun ensureDraftState(draftKey: DraftKey): DraftStateWrapper {
        return drafts.updateAndGet {
            if (draftKey in it) {
                it
            } else {
                (it + (draftKey to DraftStateWrapper())).toPersistentMap()
            }
        }.getValue(draftKey)
    }

    fun followSendInProgress(draftKey: DraftKey?): Flow<Boolean> {
        return if (draftKey == null) {
            flowOf(false)
        } else {
            sendInProgress.map { it.contains(draftKey) }
        }
    }

    fun followComposerTextFieldState(draftKey: DraftKey): Flow<MatrixMarkdownTextFieldState> = drafts.map {
        it[draftKey]?.textFieldState ?: ensureDraftState(draftKey).textFieldState
    }

    @OptIn(ExperimentalCoroutinesApi::class)
    fun followComposerState(draftKey: DraftKey?, permissions: Flow<ConversationPermissions?>): Flow<ComposerState> {
        return if (draftKey == null) {
            flowOf(ComposerState.ComposerLessTimeline)
        } else {
            combine(
                drafts,
               permissions
            ) { drafts, permissions ->
                val draft = drafts[draftKey]
                val draftAllowed = when (draft?.auxState?.type) {
                    DraftType.REACTION -> permissions?.canSendReactions != false
                    else -> permissions?.canSendMessages != false
                }
                Pair(draftAllowed, draft.takeIf { draftAllowed })
            }
                .distinctUntilChanged()
                .flatMapLatest { (draftAllowed, draft) ->
                    if (draftAllowed) {
                        snapshotFlow {
                            draft?.snapshot() ?: DraftValue()
                        }
                    } else {
                        flowOf(ComposerState.NoSendPermission)
                    }
                }
        }
    }

    private fun DraftAuxState.sanitized(): DraftAuxState {
        var result = this
        // Enforce draft type were it's clear, rather than dropping the reference on accident
        if (attachment != null && type != DraftType.ATTACHMENT) {
            log.w("Unexpected attachment for draft type $type, enforce attachment")
            result = result.copy(type = DraftType.ATTACHMENT)
        }
        // Clear draft types with insufficient information
        val isDraftTypeFulfilled = when (type) {
            DraftType.TEXT,
            DraftType.NOTICE,
            DraftType.EMOTE,
            DraftType.STICKER -> true
            DraftType.EDIT,
            DraftType.EDIT_CAPTION -> editEventId != null
            DraftType.REACTION -> inReplyTo != null
            DraftType.ATTACHMENT -> attachment != null
            DraftType.CUSTOM_EVENT,
            DraftType.CUSTOM_STATE_EVENT -> customEventType != null
        }
        if (!isDraftTypeFulfilled) {
            log.e("Unsatisfied draft type $type, fall back to text")
            result = result.copy(type = DraftType.TEXT)
        }
        // initial body sanity
        val expectInitialBody = if (editEventId == null) {
            ""
        } else {
            null
        }
        if (expectInitialBody != null && initialBody != expectInitialBody) {
            log.w("Unexpected initial body for draft type $type, edit $editEventId, correcting")
            result = result.copy(initialBody = expectInitialBody)
        }
        return result
    }
}

val MatrixInlineEntity.textRange: TextRange
    get() = TextRange(start, end)

fun MatrixMarkdownContent.toFormattedDraft(
    format: ComposerFormat,
    markdownFeatures: Set<MarkdownFeature>,
): MatrixFormattedMessageDraft {
    val body = when (format) {
        ComposerFormat.MARKDOWN -> return MatrixMarkdownParser(markdownFeatures).toDraft(this)
        ComposerFormat.HTML -> {
            val parser = MatrixMarkdownParser(emptySet())
            expandEntities { entity, visibleText ->
                parser.toHtml(visibleText, listOf(entity.moved(0, visibleText.length)))
            }
        }
        ComposerFormat.PLAIN -> expandEntities { entity, visibleText ->
            when (entity) {
                is MatrixInlineEntity.UserMention -> entity.userId
                else -> entity.sentText(visibleText)
            }
        }
    }
    return MatrixFormattedMessageDraft(
        body = body,
        formattedBody = body.takeIf { format == ComposerFormat.HTML },
        mentionedUserIds = entities.filterIsInstance<MatrixInlineEntity.UserMention>().map { it.userId }.distinct(),
        mentionsRoom = entities.any { it is MatrixInlineEntity.RoomMention },
    )
}

private inline fun MatrixMarkdownContent.expandEntities(
    render: (MatrixInlineEntity, String) -> String,
): String = buildString {
    var offset = 0
    for (entity in entities) {
        append(text, offset, entity.start)
        append(render(entity, text.substring(entity.start, entity.end)))
        offset = entity.end
    }
    append(text, offset, text.length)
}.trim()

val MatrixFormattedMessageDraft.intentionalMentions: List<IntentionalMention>
    get() = mentionedUserIds.map { IntentionalMention.User(UserId(it)) } + listOfNotNull(
        IntentionalMention.Room.takeIf { mentionsRoom }
    )
