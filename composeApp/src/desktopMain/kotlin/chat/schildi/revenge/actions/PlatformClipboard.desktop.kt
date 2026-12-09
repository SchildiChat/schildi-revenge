@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package chat.schildi.revenge.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.asAwtTransferable
import com.beeper.android.messageformat.markdown.MatrixInlineEntity
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.datatransfer.Transferable

private val roomMentionFlavor = DataFlavor("application/vnd.chat.schildi.revenge.room-mention-v1;class=java.lang.String")
private val composerEntitiesFlavor = DataFlavor("application/vnd.chat.schildi.revenge.composer-entities-v1;class=java.lang.String")

actual fun platformTextClipEntry(
    content: String,
    formatted: FormattedClipboardMessage?,
    composerEntities: List<MatrixInlineEntity>,
): ClipEntry {
    val extraData = buildMap {
        if (formatted != null && formatted.html.isUsableClipboardHtml()) {
            put(DataFlavor.fragmentHtmlFlavor, formatted.html)
            put(roomMentionFlavor, formatted.hasRoomMention.toString())
        }
        composerEntities.encodeClipboardEntities()?.let { put(composerEntitiesFlavor, it) }
    }
    return ClipEntry(
        if (extraData.isEmpty())
            StringSelection(content)
        else
            ClipboardTextTransferable(content, extraData)
    )
}

private class ClipboardTextTransferable(text: String, private val extraData: Map<DataFlavor, String>) : Transferable {
    private val plainText = StringSelection(text)

    override fun getTransferDataFlavors() = plainText.transferDataFlavors + extraData.keys

    override fun isDataFlavorSupported(flavor: DataFlavor) = flavor in extraData || plainText.isDataFlavorSupported(flavor)

    override fun getTransferData(flavor: DataFlavor): Any = extraData[flavor] ?: plainText.getTransferData(flavor)
}

private fun ClipEntry.readString(flavor: DataFlavor): String? = asAwtTransferable
    ?.takeIf { it.isDataFlavorSupported(flavor) }
    ?.let { runCatching { it.getTransferData(flavor) as? String }.getOrNull() }

internal actual fun ClipEntry.readClipboardText(): String? = readString(DataFlavor.stringFlavor)

internal actual fun ClipEntry.readComposerEntitiesPayload(): String? = readString(composerEntitiesFlavor)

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
