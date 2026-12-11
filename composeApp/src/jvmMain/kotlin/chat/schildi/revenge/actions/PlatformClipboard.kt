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

@Composable
internal expect fun Modifier.platformReceiveHtmlPaste(onPaste: (String) -> Unit): Modifier
