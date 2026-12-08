package chat.schildi.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

data class AvatarColors(
    val background: Color,
    val foreground: Color,
)

val scAvatarColorsDark = listOf(
    AvatarColors(background = MaterialColor.Blue50, foreground = MaterialColor.Blue400),
    AvatarColors(background = MaterialColor.Red50, foreground = MaterialColor.Red400),
    AvatarColors(background = MaterialColor.Green50, foreground = MaterialColor.Green400),
    AvatarColors(background = MaterialColor.Pink50, foreground = MaterialColor.Pink400),
    AvatarColors(background = MaterialColor.Orange50, foreground = MaterialColor.Orange400),
    AvatarColors(background = MaterialColor.Cyan50, foreground = MaterialColor.Cyan400),
    AvatarColors(background = MaterialColor.Purple50, foreground = MaterialColor.Purple300),
    AvatarColors(background = MaterialColor.Lime50, foreground = MaterialColor.Lime500),
)

val scAvatarColorsLight = scAvatarColorsDark

// Same hash as Element X / SchildiChat Next (sum of char codes modulo palette size)
@Composable
fun scAvatarColorsFor(id: String): AvatarColors {
    val colors = if (MaterialTheme.scExposures.isDarkTheme) scAvatarColorsDark else scAvatarColorsLight
    return colors[id.sumOf { it.code } % colors.size]
}
