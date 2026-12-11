@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package chat.schildi.revenge.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.asAwtTransferable
import coil3.PlatformContext
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.io.File

internal actual fun platformTextClipEntry(content: String): ClipEntry = ClipEntry(StringSelection(content))

private fun ClipEntry.readString(flavor: DataFlavor): String? = asAwtTransferable
    ?.takeIf { it.isDataFlavorSupported(flavor) }
    ?.let { runCatching { it.getTransferData(flavor) as? String }.getOrNull() }

internal actual fun ClipEntry.readClipboardText(): String? = readString(DataFlavor.stringFlavor)

internal actual fun platformGetClipboardEntry(context: PlatformContext): ClipEntry? =
    runCatching { Toolkit.getDefaultToolkit().systemClipboard.getContents(null) }.getOrNull()?.let { ClipEntry(it) }

internal actual fun ClipEntry.readClipboardFiles(): List<File> {
    val contents = asAwtTransferable ?: return emptyList()
    if (!contents.isDataFlavorSupported(DataFlavor.javaFileListFlavor)) return emptyList()
    val files = runCatching { contents.getTransferData(DataFlavor.javaFileListFlavor) as? List<*> }.getOrNull()
    return files?.filterIsInstance<File>().orEmpty()
}

internal actual fun ClipEntry.readClipboardHtml(): String? =
    sequenceOf(DataFlavor.fragmentHtmlFlavor, DataFlavor.selectionHtmlFlavor, DataFlavor.allHtmlFlavor)
        .mapNotNull { readString(it) }
        .firstOrNull { it.isNotBlank() }

// Only key-binding-based support on desktop for now
@Composable
internal actual fun Modifier.platformReceiveHtmlPaste(onPaste: (String) -> Unit): Modifier = this
