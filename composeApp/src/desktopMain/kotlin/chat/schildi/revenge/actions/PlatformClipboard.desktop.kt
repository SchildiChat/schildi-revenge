@file:OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)

package chat.schildi.revenge.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import androidx.compose.ui.platform.asAwtTransferable
import chat.schildi.revenge.util.filepicker.ComposerAttachmentCache
import co.touchlab.kermit.Logger
import coil3.PlatformContext
import java.awt.Image
import java.awt.Toolkit
import java.awt.datatransfer.DataFlavor
import java.awt.datatransfer.StringSelection
import java.awt.image.BufferedImage
import java.io.File
import javax.imageio.ImageIO

private val log = Logger.withTag("Clipboard")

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

internal actual fun ClipEntry.hasClipboardAttachment(): Boolean =
    asAwtTransferable?.isDataFlavorSupported(DataFlavor.imageFlavor) == true

internal actual fun ClipEntry.readClipboardAttachment(): ClipboardAttachment? {
    val contents = asAwtTransferable ?: return null
    if (!contents.isDataFlavorSupported(DataFlavor.imageFlavor)) return null
    val image = runCatching { contents.getTransferData(DataFlavor.imageFlavor) as? Image }
        .getOrElse { t ->
            log.w("Failed to read image from clipboard", t)
            null
        } ?: return null
    val width = image.getWidth(null)
    val height = image.getHeight(null)
    if (width <= 0 || height <= 0) return null
    val file = runCatching { ComposerAttachmentCache.createImportFile("image/png", null) }
        .getOrElse { t ->
            log.w("Failed to create clipboard attachment cache file", t)
            null
        } ?: return null
    return runCatching {
        val bufferedImage = BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB)
        val graphics = bufferedImage.createGraphics()
        try {
            graphics.drawImage(image, 0, 0, null)
        } finally {
            graphics.dispose()
        }
        if (!ImageIO.write(bufferedImage, "png", file)) error("ImageIO.write returned false")
        ClipboardAttachment(file, "image/png")
    }.getOrElse { t ->
        log.w("Failed to encode clipboard image as PNG", t)
        file.parentFile?.deleteRecursively()
        null
    }
}

// Only key-binding-based support on desktop for now
@Composable
internal actual fun Modifier.platformReceiveComposerContent(
    onPasteHtml: ((String) -> Unit)?,
    onAttachment: (read: () -> ClipboardAttachment?) -> Boolean,
): Modifier = this
