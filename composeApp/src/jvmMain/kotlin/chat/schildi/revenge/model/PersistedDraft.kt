package chat.schildi.revenge.model

import androidx.compose.ui.text.TextRange
import co.touchlab.kermit.Logger
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState
import com.beeper.android.messageformat.markdown.MatrixInlineEntity
import com.beeper.android.messageformat.markdown.validIn
import io.element.android.libraries.matrix.api.core.EventId
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.ThreadId
import io.element.android.libraries.matrix.api.timeline.item.event.InReplyTo
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.Serializable
import java.io.File

@Serializable
internal data class PersistedDraft(
    val sessionId: String,
    val roomId: String,
    val threadId: String? = null,
    val type: DraftType,
    val text: String,
    val entities: List<MatrixInlineEntity> = emptyList(),
    val replyToEventId: String? = null,
    val attachment: PersistedAttachment? = null,
) {
    fun key() = DraftKey(SessionId(sessionId), RoomId(roomId), threadId?.let(::ThreadId))

    suspend fun restore(): DraftStateWrapper? {
        val persistedType = type.persistedType() ?: return null
        val restoredAttachment = attachment?.takeIf { persistedType == DraftType.ATTACHMENT }
            ?.restore()
        if (restoredAttachment == null && text.isBlank()) return null
        val restoredType = if (persistedType == DraftType.ATTACHMENT && restoredAttachment == null) {
            DraftType.TEXT
        } else {
            persistedType
        }
        return DraftStateWrapper(
            textFieldState = MatrixMarkdownTextFieldState(
                initialText = text,
                initialSelection = TextRange(text.length),
                initialEntities = entities.validIn(text),
            ),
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
                attachment = attachment,
            )
        }
    }
}

internal fun DraftType.persistedType(): DraftType? = when (this) {
    DraftType.TEXT, DraftType.NOTICE, DraftType.EMOTE, DraftType.ATTACHMENT -> this
    else -> null
}

@Serializable
internal data class PersistedAttachment(
    val path: String,
    val mimeType: String? = null,
    val isAppOwned: Boolean = false,
) {
    suspend fun restore(): Attachment? {
        try {
            val file = File(path)
            if (!file.isAbsolute || !file.isFile) return null
            return buildAttachmentForFile(file, mimeType, isAppOwned)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Logger.withTag("DraftRepo").w("Could not restore a draft attachment", e)
            return null
        }
    }
}

internal fun Attachment.toPersistedAttachment() = PersistedAttachment(
    path = file.absolutePath,
    mimeType = when (this) {
        is Attachment.Audio -> audioInfo.mimetype
        is Attachment.Generic -> fileInfo.mimetype
        is Attachment.Image -> imageInfo.mimetype
        is Attachment.Video -> videoInfo.mimetype
    },
    isAppOwned = isFileAppOwned,
)
