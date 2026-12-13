package chat.schildi.revenge.compose.destination.conversation.event.sender

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.revenge.compose.components.SelectionContainerUnlessTouch
import chat.schildi.revenge.compose.components.WithTooltip
import chat.schildi.theme.LocalMessageStyle
import chat.schildi.theme.powerLevelToColor
import chat.schildi.theme.roundRobinColorForUser
import chat.schildi.theme.scExposures
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.room.RoomMember
import io.element.android.libraries.matrix.api.timeline.item.event.PerMessageProfile
import io.element.android.libraries.matrix.api.timeline.item.event.ProfileDetails
import io.element.android.libraries.matrix.api.timeline.item.event.getDisplayName
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentMapOf

@Composable
fun SenderName(
    senderId: UserId,
    senderProfile: ProfileDetails,
    perMessageProfile: PerMessageProfile?,
    modifier: Modifier = Modifier,
    roomMembersById: ImmutableMap<UserId, RoomMember> = persistentMapOf(),
) {
    val nameOverride = perMessageProfile?.displayName?.takeIf { it != senderProfile.getDisplayName() }
    val renderedName = when (senderProfile) {
        is ProfileDetails.Ready -> buildAnnotatedString {
            if (senderProfile.displayName == null && nameOverride == null) {
                append(senderId.value)
            } else {
                append(nameOverride ?: senderProfile.displayName)
                if (senderProfile.displayNameAmbiguous || nameOverride != null) {
                    append(" ")
                    withStyle(
                        SpanStyle(color = MaterialTheme.colorScheme.onSurfaceVariant)
                    ) {
                        when {
                            senderProfile.displayNameAmbiguous && nameOverride != null -> {
                                append(senderProfile.displayName)
                                append(" ")
                                append(senderId.value)
                            }
                            nameOverride != null -> append(senderProfile.displayName)
                            else -> append(senderId.value)
                        }
                    }
                }
            }
        }
        else -> AnnotatedString(senderId.value)
    }
    WithTooltip(senderId.value, modifier, hoverOnly = true) {
        SelectionContainerUnlessTouch {
            Text(
                text = renderedName,
                color = when (LocalMessageStyle.current.senderColorMode) {
                    ScPrefs.SenderNameColorMode.ACCENT -> MaterialTheme.scExposures.accentColor
                    ScPrefs.SenderNameColorMode.USER_ID_HASH -> roundRobinColorForUser(senderId).foreground
                    ScPrefs.SenderNameColorMode.POWER_LEVEL -> powerLevelToColor(roomMembersById[senderId]?.powerLevel)
                },
                style = MaterialTheme.typography.labelLarge,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}
