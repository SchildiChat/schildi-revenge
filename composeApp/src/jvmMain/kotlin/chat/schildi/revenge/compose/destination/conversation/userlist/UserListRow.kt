package chat.schildi.revenge.compose.destination.conversation.userlist

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import chat.schildi.revenge.DateTimeFormat
import chat.schildi.revenge.Destination
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.actions.ActionProvider
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.actions.hierarchicalKeyboardActionProvider
import chat.schildi.revenge.actions.plainTextCopyActionWithUserId
import chat.schildi.revenge.compose.components.AvatarImage
import chat.schildi.revenge.compose.components.SelectionContainerUnlessTouch
import chat.schildi.revenge.compose.focus.keyFocusable
import chat.schildi.revenge.model.userlist.AbstractUserListViewModel
import chat.schildi.revenge.model.userlist.UserListItem
import io.element.android.libraries.matrix.api.media.MediaSource

@Composable
fun <T : UserListItem>UserListRow(
    item: T,
    viewModel: AbstractUserListViewModel<T>,
    modifier: Modifier = Modifier,
    actionProvider: ActionProvider = actionProvider(
        keyActions = viewModel.getItemActionHandler(item.userId).hierarchicalKeyboardActionProvider(),
        copyActions = plainTextCopyActionWithUserId(item.userId) { item.displayName },
        primaryAction = InteractionAction.OpenWindow(preferNewTask = false) {
            Destination.UserDetails(
                sessionId = viewModel.sessionId,
                userId = item.userId,
                roomId = viewModel.roomId,
            )
        }
    ),
    leadingContent: @Composable () -> Unit = {},
    trailingContent: @Composable () -> Unit = {},
) {
    UserListRow(
        item = item,
        actionProvider = actionProvider,
        modifier = modifier,
        leadingContent = leadingContent,
        trailingContent = trailingContent,
    )
}

@Composable
fun UserListRow(
    item: UserListItem,
    actionProvider: ActionProvider,
    modifier: Modifier = Modifier,
    leadingContent: @Composable () -> Unit = {},
    avatarBadge: @Composable BoxScope.() -> Unit = {},
    supportingContent: @Composable () -> Unit = {},
    trailingContent: @Composable () -> Unit = {},
) {
    Row(
        modifier
            .keyFocusable(
                FocusRole.LIST_ITEM,
                actionProvider = actionProvider,
            )
            .padding(horizontal = Dimens.windowPadding, vertical = Dimens.listPadding),
        horizontalArrangement = Dimens.horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingContent()
        Box {
            AvatarImage(
                source = item.avatarUrl?.let { MediaSource(it) },
                size = Dimens.Inbox.avatar,
                shape = Dimens.avatarShape,
                displayName = item.displayName ?: item.userId.value,
            )
            avatarBadge()
        }
        SelectionContainerUnlessTouch(Modifier.weight(1f)) {
            Column {
                Text(
                    item.displayName ?: item.userId.value,
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (item.displayName != null) {
                    Text(
                        item.userId.value,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                supportingContent()
            }
        }
        Box {
            trailingContent()
        }
    }
}

@Composable
fun UserListTimestamp(
    timestamp: Long,
    modifier: Modifier = Modifier,
) {
    Text(
        DateTimeFormat.formatTimeOrDateTime(timestamp),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}
