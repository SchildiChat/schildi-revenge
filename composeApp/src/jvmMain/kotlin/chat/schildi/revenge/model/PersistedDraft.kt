package chat.schildi.revenge.model

import androidx.compose.ui.text.TextRange
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState
import com.beeper.android.messageformat.markdown.MatrixInlineEntity
import com.beeper.android.messageformat.markdown.validIn
import io.element.android.libraries.matrix.api.core.EventId
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.ThreadId
import io.element.android.libraries.matrix.api.timeline.item.event.InReplyTo
import kotlinx.serialization.Serializable

@Serializable
internal data class PersistedDraft(
    val sessionId: String,
    val roomId: String,
    val threadId: String? = null,
    val type: DraftType,
    val text: String,
    val entities: List<MatrixInlineEntity> = emptyList(),
    val replyToEventId: String? = null,
) {
    fun key() = DraftKey(SessionId(sessionId), RoomId(roomId), threadId?.let(::ThreadId))

    fun restore() = DraftStateWrapper(
        textFieldState = MatrixMarkdownTextFieldState(
            initialText = text,
            initialSelection = TextRange(text.length),
            initialEntities = entities.validIn(text),
        ),
        auxState = DraftAuxState(
            type = type,
            inReplyTo = replyToEventId?.let { InReplyTo.NotLoaded(EventId(it)) },
        ),
    )

    companion object {
        fun from(key: DraftKey, draft: DraftStateWrapper): PersistedDraft? {
            val type = draft.auxState.type.persistedType() ?: return null
            val content = draft.textFieldState.content
            val text = content.text
            if (text.isBlank()) return null
            return PersistedDraft(
                sessionId = key.sessionId.value,
                roomId = key.roomId.value,
                threadId = key.threadId?.value,
                type = type,
                text = text,
                entities = content.entities,
                replyToEventId = draft.auxState.inReplyTo?.eventId?.value,
            )
        }
    }
}

internal fun DraftType.persistedType(): DraftType? = when (this) {
    DraftType.TEXT, DraftType.NOTICE, DraftType.EMOTE -> this
    DraftType.ATTACHMENT -> DraftType.TEXT
    else -> null
}
