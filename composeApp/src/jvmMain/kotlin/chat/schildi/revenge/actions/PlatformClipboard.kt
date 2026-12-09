package chat.schildi.revenge.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry

expect fun platformTextClipEntry(content: String, formatted: FormattedClipboardMessage? = null): ClipEntry

internal expect fun ClipEntry.readClipboardText(): String?
internal expect fun ClipEntry.readFormattedMessage(): FormattedClipboardMessage?

@Composable
internal expect fun Modifier.platformReceiveFormattedPaste(onPaste: (ClipEntry) -> Boolean): Modifier

data class FormattedClipboardMessage(
    val html: String,
    val hasRoomMention: Boolean = false,
)

// Leave room for the plain-text body and other data in Android's Binder transaction.
private const val MAX_CLIPBOARD_HTML_LENGTH = 64 * 1024

internal fun String.isUsableClipboardHtml(): Boolean = length <= MAX_CLIPBOARD_HTML_LENGTH && isNotBlank()
