package chat.schildi.revenge.actions

import android.content.ClipData
import android.content.ClipboardManager
import android.os.PersistableBundle
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.content.TransferableContent
import androidx.compose.foundation.content.contentReceiver
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import coil3.PlatformContext
import java.io.File
import com.beeper.android.messageformat.markdown.MatrixInlineEntity

private const val ROOM_MENTION_KEY = "chat.schildi.revenge.clipboard.has_room_mention.v1"
private const val COMPOSER_ENTITIES_KEY = "chat.schildi.revenge.clipboard.composer_entities.v1"

actual fun platformTextClipEntry(
    content: String,
    formatted: FormattedClipboardMessage?,
    composerEntities: List<MatrixInlineEntity>,
): ClipEntry {
    val clip = if (formatted != null && formatted.html.isUsableClipboardHtml()) {
        ClipData.newHtmlText(null, content, formatted.html).apply {
            description.extras = PersistableBundle().apply { putBoolean(ROOM_MENTION_KEY, formatted.hasRoomMention) }
        }
    } else {
        ClipData.newPlainText(null, content)
    }
    composerEntities.encodeClipboardEntities()?.let { payload ->
        clip.description.extras = (clip.description.extras ?: PersistableBundle()).apply {
            putString(COMPOSER_ENTITIES_KEY, payload)
        }
    }
    return ClipEntry(clip)
}

internal actual fun platformGetClipboardEntry(context: PlatformContext): ClipEntry? =
    context.getSystemService(ClipboardManager::class.java)?.primaryClip?.let { ClipEntry(it) }

// Android clipboard attachments are typically content URIs, not local files.
internal actual fun ClipEntry.readClipboardFiles(): List<File> = emptyList()

internal actual fun ClipEntry.readClipboardText(): String? = (0 until clipData.itemCount)
    .mapNotNull { clipData.getItemAt(it).text?.toString() }
    .takeIf { it.isNotEmpty() }
    ?.joinToString("\n")

internal actual fun ClipEntry.readComposerEntitiesPayload(): String? =
    if (clipData.itemCount == 1) clipData.description.extras?.getString(COMPOSER_ENTITIES_KEY) else null

internal actual fun ClipEntry.readFormattedMessage(): FormattedClipboardMessage? {
    if (clipData.itemCount != 1) return null
    val html = clipData.getItemAt(0).htmlText?.takeIf { it.isUsableClipboardHtml() } ?: return null
    return FormattedClipboardMessage(
        html,
        hasRoomMention = clipData.description.extras?.getBoolean(ROOM_MENTION_KEY) == true
    )
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal actual fun Modifier.platformReceiveFormattedPaste(onPaste: (ClipEntry) -> Boolean): Modifier =
    contentReceiver { content ->
        if (content.source == TransferableContent.Source.Clipboard && onPaste(content.clipEntry)) null else content
    }
