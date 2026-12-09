package chat.schildi.revenge.compose.util

import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.text.TextRange
import chat.schildi.lib.preferences.ComposerFormat
import chat.schildi.revenge.MessageFormatDefaults
import chat.schildi.revenge.actions.readComposerContent
import chat.schildi.revenge.actions.readFormattedMessage
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState
import com.beeper.android.messageformat.markdown.MarkdownFeature
import com.beeper.android.messageformat.markdown.MatrixMarkdownContent
import com.beeper.android.messageformat.markdown.MatrixMarkdownParser

fun MatrixMarkdownTextFieldState.insertAtCursor(insert: String) = edit {
    val start = selection.min
    replace(selection.min, selection.max, insert)
    selection = TextRange(start + insert.length)
}

internal fun MatrixMarkdownTextFieldState.selectedContent(): MatrixMarkdownContent? {
    val selected = selection
    if (selected.collapsed) return null
    val current = content
    val entities = current.entities
        .filter { it.start >= selected.min && it.end <= selected.max }
        .map { it.moved(it.start - selected.min, it.end - selected.min) }
    return MatrixMarkdownContent(current.text.substring(selected.min, selected.max), entities)
}

internal fun MatrixMarkdownTextFieldState.pasteFormattedMessage(
    clip: ClipEntry,
    format: ComposerFormat,
    features: Set<MarkdownFeature>,
): Boolean {
    if (format == ComposerFormat.PLAIN) return false
    if (format == ComposerFormat.MARKDOWN) {
        clip.readComposerContent()?.let {
            insertContentAtCursor(it)
            return true
        }
    }
    val message = clip.readFormattedMessage() ?: return false
    val inserted = when (format) {
        ComposerFormat.PLAIN -> return false
        ComposerFormat.MARKDOWN -> runCatching {
            MatrixMarkdownParser(features, MessageFormatDefaults.composerParseStyle)
                .fromHtml(message.html, allowRoomMention = message.hasRoomMention)
        }.getOrNull() ?: return false
        ComposerFormat.HTML -> MatrixMarkdownContent(message.html)
    }
    if (inserted.text.isEmpty()) return false
    if (inserted.entities.isEmpty()) {
        insertAtCursor(inserted.text)
    } else {
        insertContentAtCursor(inserted)
    }
    return true
}

private fun MatrixMarkdownTextFieldState.insertContentAtCursor(inserted: MatrixMarkdownContent) {
    val current = content
    val selected = selection
    val start = current.entities.firstOrNull { it.start < selected.min && selected.min < it.end }?.start ?: selected.min
    val end = current.entities.firstOrNull { it.start < selected.max && selected.max < it.end }?.end ?: selected.max
    val cursor = start + inserted.text.length
    val shift = cursor - end
    val entities = current.entities.mapNotNull {
        when {
            it.end <= start -> it
            it.start >= end -> it.moved(it.start + shift, it.end + shift)
            else -> null
        }
    } + inserted.entities.map { it.moved(it.start + start, it.end + start) }
    setContent(current.text.replaceRange(start, end, inserted.text), entities, TextRange(cursor))
}
