package chat.schildi.revenge.compose.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextOverflow
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.actions.ActionProvider
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.compose.focus.keyFocusable
import io.element.android.libraries.matrix.api.media.MediaSource
import kotlin.uuid.Uuid

@Composable
fun DiscoverableRoomRow(
    displayName: String,
    avatarUrl: String?,
    description: AnnotatedString?,
    focusId: Uuid,
    actionProvider: ActionProvider,
    modifier: Modifier = Modifier,
    avatarBadge: @Composable BoxScope.() -> Unit = {},
    supportingContent: @Composable () -> Unit = {},
    trailingContent: @Composable () -> Unit = {},
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .heightIn(min = Dimens.Inbox.avatar + Dimens.listPadding * 2)
            .keyFocusable(
                FocusRole.LIST_ITEM,
                focusId,
                actionProvider = actionProvider,
            )
            .padding(
                horizontal = Dimens.windowPadding,
                vertical = Dimens.listPadding,
            ),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box {
            AvatarImage(
                source = avatarUrl?.let(::MediaSource),
                size = Dimens.Inbox.avatar,
                displayName = displayName,
            )
            avatarBadge()
        }
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(
                    start = Dimens.Inbox.avatarItemPadding,
                    end = Dimens.horizontalItemPaddingBig,
                ),
            verticalArrangement = Arrangement.spacedBy(Dimens.listPaddingSmall, Alignment.CenterVertically),
        ) {
            Text(
                style = MaterialTheme.typography.titleMedium,
                text = displayName,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!description.isNullOrBlank()) {
                Text(
                    style = MaterialTheme.typography.bodyMedium,
                    text = description,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            supportingContent()
        }
        trailingContent()
    }
}
