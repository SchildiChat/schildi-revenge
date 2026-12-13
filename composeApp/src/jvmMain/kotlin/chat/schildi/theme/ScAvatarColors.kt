package chat.schildi.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import io.element.android.libraries.matrix.api.core.UserId

// Generally based on Element X's AvatarColors, but not fully hooked up due to different design direction.
// Leaving the definitions in so it's easier to match Next in case we decide differently.
data class SenderColors(
    val background: Color,
    val foreground: Color,
)

private val roundRobinSenderColorsDark = listOf(
    SenderColors(background = MaterialColor.Blue50, foreground = MaterialColor.Blue400),
    SenderColors(background = MaterialColor.Red50, foreground = MaterialColor.Red400),
    SenderColors(background = MaterialColor.Green50, foreground = MaterialColor.Green400),
    SenderColors(background = MaterialColor.Pink50, foreground = MaterialColor.Pink400),
    SenderColors(background = MaterialColor.Orange50, foreground = MaterialColor.Orange400),
    SenderColors(background = MaterialColor.Cyan50, foreground = MaterialColor.Cyan400),
    SenderColors(background = MaterialColor.Purple50, foreground = MaterialColor.Purple300),
    SenderColors(background = MaterialColor.Lime50, foreground = MaterialColor.Lime500),
)

private val roundRobinSenderColorsLight = roundRobinSenderColorsDark

@Composable
fun roundRobinColorForUser(userId: UserId): SenderColors {
    val colors = if (MaterialTheme.scExposures.isDarkTheme) roundRobinSenderColorsDark else roundRobinSenderColorsLight
    val id = userId.value
    // Algorithm from Element X's AvatarColorsProvider's String.toHash()
    return colors[id.sumOf { it.code } % colors.size]
}

@Composable
fun PowerLevelColors.powerLevelToColor(powerLevel: Long?): Color =
    powerLevel?.let { resolve(it) } ?: MaterialTheme.colorScheme.onSurface


@Composable
fun powerLevelToColor(powerLevel: Long?): Color {
    return ScPowerLevelColors.powerLevelToColor(powerLevel)
}
