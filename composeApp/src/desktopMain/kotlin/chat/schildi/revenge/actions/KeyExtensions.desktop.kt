package chat.schildi.revenge.actions

import androidx.compose.ui.awt.ComposeWindow
import androidx.compose.ui.awt.awtEventOrNull
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEvent
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.nativeKeyLocation
import java.awt.KeyEventDispatcher
import java.awt.event.KeyEvent as AwtKeyEvent
import javax.swing.SwingUtilities

// AWT's legacy keyCode can disagree with the active XKB layout under Xwayland.
private val AwtKeyEvent.layoutKeyCode: Int?
    get() = extendedKeyCode.takeUnless { it == AwtKeyEvent.VK_UNDEFINED }

// Compose snapshots keyCode before onPreviewKeyEvent, including for built-in text shortcuts.
internal val layoutKeyDispatcher = KeyEventDispatcher { event ->
    val code = event.layoutKeyCode
    if (event.id != AwtKeyEvent.KEY_TYPED && code != null && code != event.keyCode &&
        SwingUtilities.getWindowAncestor(event.component) is ComposeWindow
    ) {
        event.keyCode = code
    }
    false
}

internal actual val KeyEvent.layoutAwareKey: Key
    get() {
        val extendedKeyCode = awtEventOrNull?.layoutKeyCode ?: return key
        return Key(nativeKeyCode = extendedKeyCode, nativeKeyLocation = key.nativeKeyLocation)
    }
