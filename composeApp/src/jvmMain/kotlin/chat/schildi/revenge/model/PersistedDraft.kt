package chat.schildi.revenge.model

import chat.schildi.revenge.util.MimeUtil.AttachmentKind
import co.touchlab.kermit.Logger
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState
import com.beeper.android.messageformat.markdown.MatrixInlineEntity
import com.beeper.android.messageformat.markdown.MatrixMarkdownContent
import io.element.android.libraries.matrix.api.core.EventId
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.ThreadId
import io.element.android.libraries.matrix.api.timeline.item.event.InReplyTo
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.decodeFromJsonElement

@Serializable
internal data class PersistedDraft(
    val sessionId: String,
    val roomId: String,
    val threadId: String? = null,
    val type: DraftType,
    val text: String,
    val entities: List<MatrixInlineEntity> = emptyList(),
    val replyToEventId: String? = null,
    val attachments: List<PersistedAttachment> = emptyList(),
) {
    fun key() = DraftKey(SessionId(sessionId), RoomId(roomId), threadId?.let(::ThreadId))

    suspend fun restore(): DraftStateWrapper? {
        val persistedType = type.persistedType() ?: return null
        val restoredAttachment = attachments.firstOrNull()?.takeIf { persistedType == DraftType.ATTACHMENT }
            ?.restore()
        if (restoredAttachment == null && text.isBlank()) return null
        val restoredType = if (persistedType == DraftType.ATTACHMENT && restoredAttachment == null) {
            DraftType.TEXT
        } else {
            persistedType
        }
        return DraftStateWrapper(
            textFieldState = MatrixMarkdownTextFieldState(MatrixMarkdownContent(text, entities)),
            auxState = DraftAuxState(
                type = restoredType,
                inReplyTo = replyToEventId?.let { InReplyTo.NotLoaded(EventId(it)) },
                attachment = restoredAttachment,
            ),
        )
    }

    companion object {
        fun from(key: DraftKey, draft: DraftStateWrapper): PersistedDraft? {
            val type = draft.auxState.type.persistedType() ?: return null
            val content = draft.textFieldState.content
            val attachment = draft.auxState.attachment?.takeIf { type == DraftType.ATTACHMENT }
                ?.toPersistedAttachment()
            if (content.text.isBlank() && attachment == null) return null
            return PersistedDraft(
                sessionId = key.sessionId.value,
                roomId = key.roomId.value,
                threadId = key.threadId?.value,
                type = type,
                text = content.text,
                entities = content.entities,
                replyToEventId = draft.auxState.inReplyTo?.eventId?.value,
                attachments = listOfNotNull(attachment),
            )
        }
    }
}

internal fun DraftType.persistedType(): DraftType? = when (this) {
    DraftType.TEXT, DraftType.NOTICE, DraftType.EMOTE, DraftType.ATTACHMENT -> this
    else -> null
}

private val attachmentInfoJson = Json { explicitNulls = false }

@Serializable
internal data class PersistedAttachment(
    val source: DraftAttachmentSource,
    val kind: AttachmentKind,
    val mimeType: String? = null,
    val info: JsonElement? = null,
    val isAppOwned: Boolean = false,
) {
    suspend fun restore(): Attachment? {
        try {
            return when (source) {
                is DraftAttachmentSource.Local -> {
                    val file = source.file
                    if (!file.isAbsolute || !file.isFile) return null
                    buildAttachmentForFile(file, mimeType, isAppOwned)
                }
                is DraftAttachmentSource.Remote -> {
                    val metadata = info ?: JsonObject(emptyMap())
                    when (kind) {
                        AttachmentKind.AUDIO -> Attachment.Audio(source, attachmentInfoJson.decodeFromJsonElement(metadata))
                        AttachmentKind.OTHER -> Attachment.Generic(source, attachmentInfoJson.decodeFromJsonElement(metadata))
                        AttachmentKind.IMAGE -> Attachment.Image(source, null, attachmentInfoJson.decodeFromJsonElement(metadata))
                        AttachmentKind.VIDEO -> Attachment.Video(source, null, attachmentInfoJson.decodeFromJsonElement(metadata))
                    }
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.withTag("DraftRepo").w("Could not restore a draft attachment", e)
            return null
        }
    }
}

internal fun Attachment.toPersistedAttachment() = PersistedAttachment(
    source = source,
    mimeType = when (this) {
        is Attachment.Audio -> audioInfo.mimetype
        is Attachment.Generic -> fileInfo.mimetype
        is Attachment.Image -> imageInfo.mimetype
        is Attachment.Video -> videoInfo.mimetype
    },
    kind = when (this) {
        is Attachment.Audio -> AttachmentKind.AUDIO
        is Attachment.Generic -> AttachmentKind.OTHER
        is Attachment.Image -> AttachmentKind.IMAGE
        is Attachment.Video -> AttachmentKind.VIDEO
    },
    info = info.takeIf { source is DraftAttachmentSource.Remote },
    isAppOwned = isFileAppOwned,
)
