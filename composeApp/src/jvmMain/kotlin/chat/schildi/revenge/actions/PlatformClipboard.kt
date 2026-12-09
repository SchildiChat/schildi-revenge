package chat.schildi.revenge.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import coil3.PlatformContext
import com.beeper.android.messageformat.markdown.MatrixInlineEntity
import com.beeper.android.messageformat.markdown.MatrixMarkdownContent
import com.beeper.android.messageformat.markdown.validIn
import kotlinx.serialization.json.Json
import java.io.File

expect fun platformTextClipEntry(
    content: String,
    formatted: FormattedClipboardMessage? = null,
    composerEntities: List<MatrixInlineEntity> = emptyList(),
): ClipEntry

internal expect fun ClipEntry.readClipboardText(): String?
internal expect fun ClipEntry.readClipboardFiles(): List<File>
internal expect fun platformGetClipboardEntry(context: PlatformContext): ClipEntry?
internal expect fun ClipEntry.readFormattedMessage(): FormattedClipboardMessage?
internal expect fun ClipEntry.readComposerEntitiesPayload(): String?

@Composable
internal expect fun Modifier.platformReceiveFormattedPaste(onPaste: (ClipEntry) -> Boolean): Modifier

data class FormattedClipboardMessage(
    val html: String,
    val hasRoomMention: Boolean = false,
)

// Leave room for the plain-text body and other data in Android's Binder transaction.
private const val MAX_CLIPBOARD_METADATA_LENGTH = 64 * 1024

internal fun String.isUsableClipboardHtml(): Boolean = length <= MAX_CLIPBOARD_METADATA_LENGTH && isNotBlank()

internal fun List<MatrixInlineEntity>.encodeClipboardEntities(): String? =
    takeIf { it.isNotEmpty() }?.let { Json.encodeToString(it) }
        ?.takeIf { it.length <= MAX_CLIPBOARD_METADATA_LENGTH }

internal fun ClipEntry.readComposerContent(): MatrixMarkdownContent? {
    val payload = readComposerEntitiesPayload()?.takeIf { it.length <= MAX_CLIPBOARD_METADATA_LENGTH } ?: return null
    val text = readClipboardText()?.takeIf { it.isNotEmpty() } ?: return null
    val entities = runCatching { Json.decodeFromString<List<MatrixInlineEntity>>(payload) }.getOrNull() ?: return null
    val valid = entities.validIn(text)
    if (valid.isEmpty() || valid.size != entities.size) return null
    return MatrixMarkdownContent(text, valid)
}
