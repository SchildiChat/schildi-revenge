package chat.schildi.revenge.compose.destination.conversation.userlist

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.PersonAddDisabled
import androidx.compose.material.icons.filled.PersonOff
import androidx.compose.material.icons.filled.PersonRemove
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.compose.components.ContextMenuActionEntry
import chat.schildi.revenge.compose.components.ContextMenuEntry
import chat.schildi.revenge.compose.components.isAllowed
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.config.keybindings.DestinationEnum
import chat.schildi.revenge.model.PendingAction
import chat.schildi.revenge.model.RoomMemberPermissions
import chat.schildi.revenge.model.userlist.RoomMemberItem
import chat.schildi.revenge.model.userlist.UserListItem
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.room.RoomMembershipState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_ban
import shire.res.generated.resources.action_deny_knock
import shire.res.generated.resources.action_invite
import shire.res.generated.resources.action_kick
import shire.res.generated.resources.action_unban
import shire.res.generated.resources.action_uninvite
import shire.res.generated.resources.action_view_profile
import shire.res.generated.resources.action_view_user

@Composable
fun UserListItem.contextMenu(
    sessionId: SessionId,
    roomId: RoomId,
    permissions: RoomMemberPermissions?,
    isSubmenu: Boolean = false,
): ImmutableList<ContextMenuEntry> {
    val roomMember = (this as? RoomMemberItem)?.value
    val canInvite = permissions?.canInvite == true && when (membership) {
        RoomMembershipState.KNOCK,
        RoomMembershipState.LEAVE,
        null -> true
        RoomMembershipState.JOIN,
        RoomMembershipState.INVITE,
        RoomMembershipState.BAN -> false
    }
    val outranksMember = roomMember != null && permissions != null && permissions.ownPowerLevel > roomMember.powerLevel
    val canKick = outranksMember && permissions.canKick
    val canBan = outranksMember && permissions.canBan
    return listOfNotNull(
        ContextMenuActionEntry(
            Res.string.action_invite.toStringHolder(),
            rememberVectorPainter(Icons.Default.PersonAdd),
            Action.Room.InviteUser,
            actionArgs = persistentListOf(userId.value),
            enabled = PendingAction.UserInvite(sessionId, roomId, userId).isAllowed(),
            keyboardShortcut = Key.I,
            dismissParentsOnAutoClose = isSubmenu,
        ).takeIf { canInvite },
        ContextMenuActionEntry(
            if (isSubmenu) {
                Res.string.action_view_profile.toStringHolder()
            } else {
                Res.string.action_view_user.toStringHolder()
            },
            rememberVectorPainter(Icons.Default.Person),
            Action.Navigation.NavigateAuto,
            actionArgs = persistentListOf(DestinationEnum.UserDetails.destName, sessionId.value, userId.value, roomId.value),
            keyboardShortcut = Key.U,
            dismissParentsOnAutoClose = isSubmenu,
        ),
        ContextMenuActionEntry(
            Res.string.action_uninvite.toStringHolder(),
            rememberVectorPainter(Icons.Default.PersonAddDisabled),
            Action.Room.KickUser,
            actionArgs = persistentListOf(userId.value),
            critical = true,
            keyboardShortcut = Key.I,
            dismissParentsOnAutoClose = isSubmenu,
        ).takeIf { canKick && membership == RoomMembershipState.INVITE },
        ContextMenuActionEntry(
            Res.string.action_deny_knock.toStringHolder(),
            rememberVectorPainter(Icons.Default.PersonOff),
            Action.Room.KickUser,
            actionArgs = persistentListOf(userId.value),
            critical = true,
            keyboardShortcut = Key.D,
            dismissParentsOnAutoClose = isSubmenu,
        ).takeIf { canKick && membership == RoomMembershipState.KNOCK },
        ContextMenuActionEntry(
            Res.string.action_kick.toStringHolder(),
            rememberVectorPainter(Icons.Default.PersonRemove),
            Action.Room.KickUser,
            actionArgs = persistentListOf(userId.value),
            critical = true,
            keyboardShortcut = Key.K,
            dismissParentsOnAutoClose = isSubmenu,
        ).takeIf { canKick && membership == RoomMembershipState.JOIN },
        ContextMenuActionEntry(
            Res.string.action_ban.toStringHolder(),
            rememberVectorPainter(Icons.Default.Block),
            Action.Room.BanUser,
            actionArgs = persistentListOf(userId.value),
            critical = true,
            keyboardShortcut = Key.B,
            dismissParentsOnAutoClose = isSubmenu,
        ).takeIf { canBan && membership != RoomMembershipState.BAN },
        ContextMenuActionEntry(
            Res.string.action_unban.toStringHolder(),
            rememberVectorPainter(Icons.Default.LockOpen),
            Action.Room.UnbanUser,
            actionArgs = persistentListOf(userId.value),
            critical = true,
            keyboardShortcut = Key.B,
            dismissParentsOnAutoClose = isSubmenu,
        ).takeIf { canKick && canBan && membership == RoomMembershipState.BAN },
    ).toPersistentList()
}
