package chat.schildi.revenge.compose.util

import androidx.compose.ui.text.TextRange
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState

internal fun MatrixMarkdownTextFieldState.insertAtCursor(text: String) = edit {
    val start = selection.min
    replace(start, selection.max, text)
    selection = TextRange(start + text.length)
}
