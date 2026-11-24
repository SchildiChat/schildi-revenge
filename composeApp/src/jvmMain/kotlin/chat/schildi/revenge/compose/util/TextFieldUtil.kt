package chat.schildi.revenge.compose.util

import androidx.compose.ui.text.TextRange
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState

fun MatrixMarkdownTextFieldState.insertAtCursor(insert: String) = edit {
    val start = selection.min
    replace(selection.min, selection.max, insert)
    selection = TextRange(start + insert.length)
}
