package chat.schildi.revenge.compose.destination.conversation.event.sender

import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import chat.schildi.revenge.compose.components.ContextMenuEntry
import chat.schildi.revenge.compose.destination.conversation.userlist.contextMenu
import chat.schildi.revenge.model.RoomMemberPermissions
import chat.schildi.revenge.model.userlist.RoomMemberItem
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.room.RoomMember
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf

data class UserMenuContext(
    val sessionId: SessionId,
    val roomId: RoomId,
    val roomMembersById: ImmutableMap<UserId, RoomMember>,
    val permissions: RoomMemberPermissions?,
)

val LocalUserMenuContext = compositionLocalOf<UserMenuContext?> { null }

@Composable
fun UserMenuContext.contextMenu(userId: UserId): ImmutableList<ContextMenuEntry> {
    val roomMember = roomMembersById[userId]
    if (roomMember == null || permissions == null || !permissions.canKick && !permissions.canBan) {
        return persistentListOf()
    }
    return RoomMemberItem(roomMember).contextMenu(
        sessionId,
        roomId,
        permissions.copy(canInvite = false),
        isSubmenu = true,
    ).takeIf { it.size > 1 } ?: persistentListOf()
}
