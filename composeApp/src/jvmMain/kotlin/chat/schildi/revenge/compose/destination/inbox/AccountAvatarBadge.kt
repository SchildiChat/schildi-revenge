package chat.schildi.revenge.compose.destination.inbox

import androidx.compose.foundation.background
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.compose.components.AvatarImage
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.user.MatrixUser

@Composable
fun AccountAvatarBadge(
    user: MatrixUser,
    modifier: Modifier = Modifier,
) {
    AvatarImage(
        source = user.avatarUrl?.let(::MediaSource),
        size = Dimens.Inbox.accountAvatar,
        shape = Dimens.ownAccountAvatarShape,
        displayName = user.displayName ?: user.userId.value,
        // Fallback avatars are translucent, so make sure the badge stays readable on top of other avatars
        modifier = modifier.background(MaterialTheme.colorScheme.surface, Dimens.ownAccountAvatarShape),
    )
}
