package chat.schildi.revenge.compose.destination.conversation.userlist

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import chat.schildi.revenge.model.userlist.RoomMemberItem
import chat.schildi.revenge.model.userlist.RoomMemberListPermissions
import chat.schildi.revenge.model.userlist.RoomMemberListViewModel
import chat.schildi.revenge.model.userlist.UserListItem
import chat.schildi.revenge.plaintext.RoomMembershipFormat
import chat.schildi.revenge.plaintext.UserRoleFormat
import io.element.android.libraries.matrix.api.room.RoomMember.Role
import io.element.android.libraries.matrix.api.room.RoomMembershipState

@Composable
fun RoomMemberRow(
    item: UserListItem,
    viewModel: RoomMemberListViewModel,
    permissions: RoomMemberListPermissions?,
    modifier: Modifier = Modifier,
    showJoined: Boolean = false,
) {
    val roomMember = (item as? RoomMemberItem)?.value
    val membership = item.membership
    UserListRow(
        item = item,
        viewModel = viewModel,
        modifier = modifier,
        contextMenu = item.contextMenu(
            viewModel.sessionId,
            viewModel.roomId,
            permissions,
        ),
    ) {
        Column {
            if (roomMember != null && roomMember.role != Role.User) {
                Text(
                    text = UserRoleFormat.formatUserRoleWithPowerLevel(
                        roomMember.role,
                        roomMember.powerLevel.takeIf { it != Long.MAX_VALUE },
                    ).render(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (membership != null && (showJoined || membership != RoomMembershipState.JOIN)) {
                Text(
                    text = RoomMembershipFormat.formatRoomMembership(membership).render(),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
}
