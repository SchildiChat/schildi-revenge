@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package chat.schildi.revenge.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.asAwtTransferable
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable

private val roomMentionFlavor = DataFlavor("application/vnd.chat.schildi.revenge.room-mention-v1;class=java.lang.String")

actual fun platformTextClipEntry(content: String, formatted: FormattedClipboardMessage?): ClipEntry = ClipEntry(
    if (formatted != null && formatted.html.isUsableClipboardHtml()) {
        FormattedMessageTransferable(content, formatted)
    } else {
        StringSelection(content)
    }
)

private class FormattedMessageTransferable(text: String, private val formatted: FormattedClipboardMessage) : Transferable {
    private val plainText = StringSelection(text)

    override fun getTransferDataFlavors() = plainText.transferDataFlavors + DataFlavor.fragmentHtmlFlavor + roomMentionFlavor

    override fun isDataFlavorSupported(flavor: DataFlavor) =
        flavor == DataFlavor.fragmentHtmlFlavor || flavor == roomMentionFlavor || plainText.isDataFlavorSupported(flavor)

    override fun getTransferData(flavor: DataFlavor): Any = when (flavor) {
        DataFlavor.fragmentHtmlFlavor -> formatted.html
        roomMentionFlavor -> formatted.hasRoomMention.toString()
        else -> plainText.getTransferData(flavor)
    }
}

private fun ClipEntry.readString(flavor: DataFlavor): String? = asAwtTransferable
    ?.takeIf { it.isDataFlavorSupported(flavor) }
    ?.let { runCatching { it.getTransferData(flavor) as? String }.getOrNull() }

internal actual fun ClipEntry.readClipboardText(): String? = readString(DataFlavor.stringFlavor)

internal actual fun ClipEntry.readFormattedMessage(): FormattedClipboardMessage? {
    val html = sequenceOf(DataFlavor.fragmentHtmlFlavor, DataFlavor.selectionHtmlFlavor, DataFlavor.allHtmlFlavor)
        .mapNotNull { readString(it) }
        .firstOrNull { it.isUsableClipboardHtml() }
        ?: return null
    return FormattedClipboardMessage(html, readString(roomMentionFlavor) == "true")
}

// Only key-binding-based support on desktop for now
@Composable
internal actual fun Modifier.platformReceiveFormattedPaste(onPaste: (ClipEntry) -> Boolean): Modifier = this
