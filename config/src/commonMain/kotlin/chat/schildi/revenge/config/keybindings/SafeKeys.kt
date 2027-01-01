package chat.schildi.revenge.config.keybindings

import androidx.compose.ui.input.key.Key

val AllowedTextFieldBindingKeys = listOf(
    Key.Escape,
    Key.F1,
    Key.F2,
    Key.F3,
    Key.F4,
    Key.F5,
    Key.F6,
    Key.F7,
    Key.F8,
    Key.F9,
    Key.F10,
    Key.F11,
    Key.F12,
    Key.Tab,
)

val AllowedComposerTextFieldBindingKeys = listOf(
    // Allow setting up enter-to-send
    Key.Enter,
) + AllowedTextFieldBindingKeys

val AllowedSingleLineTextFieldBindingKeys = listOf(
    Key.DirectionUp,
    Key.DirectionDown,
    Key.DirectionLeft,
    Key.DirectionRight,
) + AllowedTextFieldBindingKeys

val ReservedTextFieldCtrlKeys = listOf(
    Key.A,
    Key.C,
    Key.V,
    Key.X,
    Key.Y,
    Key.Z,
    Key.DirectionLeft,
    Key.DirectionRight,
    Key.MoveHome,
    Key.MoveEnd,
    Key.Backspace,
    Key.Delete,
)

val ReservedSearchKeys = listOf(
    Key.Escape,
    Key.Enter,
)
