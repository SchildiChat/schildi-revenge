package chat.schildi.revenge.actions

import android.content.ClipData
import android.content.ClipboardManager
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.TransferableContent
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import coil3.PlatformContext
import java.io.File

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

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal actual fun Modifier.platformReceiveHtmlPaste(onPaste: (String) -> Unit): Modifier =
    contentReceiver { content ->
        val html = content.takeIf { it.source == TransferableContent.Source.Clipboard }
            ?.clipEntry?.readClipboardHtml() ?: return@contentReceiver content
        onPaste(html)
        null
    }
