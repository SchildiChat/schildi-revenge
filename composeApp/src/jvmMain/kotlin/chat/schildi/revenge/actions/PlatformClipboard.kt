package chat.schildi.revenge.actions

import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.ClipEntry
import coil3.PlatformContext
import java.io.File

internal expect fun platformTextClipEntry(content: String): ClipEntry

internal expect fun ClipEntry.readClipboardText(): String?
internal expect fun ClipEntry.readClipboardHtml(): String?
internal expect fun ClipEntry.readClipboardFiles(): List<File>
internal expect fun platformGetClipboardEntry(context: PlatformContext): ClipEntry?

/**
 * Clipboard content that can be attached as a file, materialized into an app-owned
 * cache file. [mimeType] is null if the platform couldn't determine it.
 */
data class ClipboardAttachment(
    val file: File,
    val mimeType: String?,
)

/**
 * Cheap check whether the clipboard may hold attachable content. Safe on the UI
 * thread for action-applicability checks; the content itself may still fail to
 * materialize later (e.g. the clipboard changed in the meantime).
 */
internal expect fun ClipEntry.hasClipboardAttachment(): Boolean

/**
 * Reads attachment content from the clipboard and writes it to an app-owned file.
 * Performs IO and must not run on the main thread. Returns null if nothing
 * attachable could be materialized.
 */
internal expect fun ClipEntry.readClipboardAttachment(): ClipboardAttachment?

@Composable
internal expect fun Modifier.platformReceiveComposerContent(
    onPasteHtml: ((String) -> Unit)?,
    onAttachment: (read: () -> ClipboardAttachment?) -> Boolean,
): Modifier
