package chat.schildi.revenge.actions

import android.content.ClipData
import android.content.ClipboardManager
import android.content.ContentResolver
import android.provider.OpenableColumns
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.TransferableContent
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import chat.schildi.revenge.RevengeApplication
import chat.schildi.revenge.util.filepicker.ComposerAttachmentCache
import co.touchlab.kermit.Logger
import coil3.PlatformContext
import java.io.File

private val log = Logger.withTag("Clipboard")

internal actual fun platformTextClipEntry(content: String): ClipEntry = ClipEntry(ClipData.newPlainText(null, content))

internal actual fun platformGetClipboardEntry(context: PlatformContext): ClipEntry? =
    context.getSystemService(ClipboardManager::class.java)?.primaryClip?.let { ClipEntry(it) }

// Android clipboard attachments are typically content URIs, not local files.
internal actual fun ClipEntry.readClipboardFiles(): List<File> = emptyList()

internal actual fun ClipEntry.readClipboardText(): String? = (0 until clipData.itemCount)
    .mapNotNull { clipData.getItemAt(it).text?.toString() }
    .takeIf { it.isNotEmpty() }
    ?.joinToString("\n")

internal actual fun ClipEntry.readClipboardHtml(): String? = clipData.takeIf { it.itemCount == 1 }
    ?.getItemAt(0)?.htmlText?.takeIf { it.isNotBlank() }

internal actual fun ClipEntry.hasClipboardAttachment(): Boolean =
    (0 until clipData.itemCount).any { clipData.getItemAt(it).uri != null }

internal actual fun ClipEntry.readClipboardAttachment(): ClipboardAttachment? {
    val resolver = RevengeApplication.instance.contentResolver
    return (0 until clipData.itemCount).firstNotNullOfOrNull { index ->
        val uri = clipData.getItemAt(index).uri ?: return@firstNotNullOfOrNull null
        val prepared = runCatching {
            val mimeType = resolver.getType(uri) ?: return@runCatching null
            val displayName = resolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
                val nameColumn = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                if (nameColumn >= 0 && cursor.moveToFirst()) cursor.getString(nameColumn) else null
            }
            mimeType to ComposerAttachmentCache.createImportFile(mimeType, displayName)
        }.getOrElse { t ->
            log.w("Failed to prepare clipboard attachment", t)
            null
        } ?: return@firstNotNullOfOrNull null
        val (mimeType, file) = prepared
        runCatching {
            val input = resolver.openInputStream(uri) ?: error("Could not open clipboard attachment")
            input.use { source ->
                file.outputStream().use(source::copyTo)
            }
            ClipboardAttachment(file, mimeType)
        }.getOrElse { t ->
            log.w("Failed to copy clipboard attachment to cache", t)
            file.parentFile?.deleteRecursively()
            null
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal actual fun Modifier.platformReceiveComposerContent(
    onPasteHtml: ((String) -> Unit)?,
    onAttachment: (read: () -> ClipboardAttachment?) -> Boolean,
): Modifier =
    contentReceiver { content ->
        val clip = content.clipEntry
        when (content.source) {
            TransferableContent.Source.Clipboard -> if (onPasteHtml != null) {
                clip.readClipboardHtml()?.let {
                    onPasteHtml(it)
                    return@contentReceiver null
                }
            }
            TransferableContent.Source.Keyboard -> Unit
            else -> return@contentReceiver content
        }
        // The composer accepts a single attachment. Leave other clips to the text field.
        if (clip.clipData.itemCount != 1 || clip.clipData.getItemAt(0).uri?.scheme != ContentResolver.SCHEME_CONTENT) {
            return@contentReceiver content
        }
        val accepted = onAttachment { content.clipEntry.readClipboardAttachment() }
        if (accepted) null else content
    }
