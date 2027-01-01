package chat.schildi.revenge.compose.destination.inbox

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material.icons.filled.Public
import androidx.compose.material.icons.filled.Settings
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.LocalDestinationState
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.LocalKeyboardActionHandler
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.compose.components.ContextMenuActionEntry
import chat.schildi.revenge.compose.components.ContextMenuCallbackEntry
import chat.schildi.revenge.compose.components.TopNavigation
import chat.schildi.revenge.compose.components.TopNavigationIcon
import chat.schildi.revenge.compose.components.TopNavigationSearchOrTitle
import chat.schildi.revenge.compose.components.WithContextMenu
import chat.schildi.revenge.compose.focus.keyFocusable
import chat.schildi.revenge.compose.focus.rememberFocusId
import chat.schildi.revenge.config.keybindings.Action
import io.element.android.libraries.matrix.api.core.SessionId
import kotlinx.collections.immutable.persistentListOf
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_find_public_rooms
import shire.res.generated.resources.action_find_users
import shire.res.generated.resources.action_new_room
import shire.res.generated.resources.app_title_short
import shire.res.generated.resources.create_room
import shire.res.generated.resources.hint_settings

@Composable
fun InboxTopNavigation(
    title: String?,
    hasSessions: Boolean,
    preferredSessionId: SessionId? = null,
) {
    TopNavigation {
        val destinationState = LocalDestinationState.current
        TopNavigationSearchOrTitle(title ?: stringResource(Res.string.app_title_short))
        if (destinationState != null) {
            if (hasSessions) {
                val keyHandler = LocalKeyboardActionHandler.current
                val focusId = rememberFocusId()
                WithContextMenu(
                    focusId = focusId,
                    entries = persistentListOf(
                        ContextMenuActionEntry(
                            Res.string.action_find_users.toStringHolder(),
                            rememberVectorPainter(Icons.Default.PersonSearch),
                            Action.Global.SearchUsers,
                            keyboardShortcut = Key.U,
                        ),
                        ContextMenuActionEntry(
                            Res.string.action_find_public_rooms.toStringHolder(),
                            rememberVectorPainter(Icons.Default.Public),
                            Action.Inbox.SearchPublicRooms,
                            keyboardShortcut = Key.P,
                        ),
                        ContextMenuCallbackEntry(
                            Res.string.action_new_room.toStringHolder(),
                            rememberVectorPainter(Icons.Default.Group),
                            action = {
                                destinationState.navigate(Destination.CreateRoom(preferredSessionId))
                                ActionResult.Success()
                            },
                            keyboardShortcut = Key.R,
                        ),
                    ),
                ) { openContextMenu ->
                    TopNavigationIcon(
                        Icons.Default.Add,
                        stringResource(Res.string.action_new_room),
                        modifier = Modifier.keyFocusable(
                            FocusRole.SHADOW_ITEM,
                            id = focusId,
                            actionProvider = actionProvider(
                                primaryAction = openContextMenu,
                            ),
                            addClickListener = false,
                        ),
                    ) {
                        openContextMenu ?: return@TopNavigationIcon
                        keyHandler.executeAction(openContextMenu, destinationState)
                    }
                }
            }
            TopNavigationIcon(
                Icons.Default.Settings,
                stringResource(Res.string.hint_settings)
            ) {
                destinationState.navigate(Destination.Settings())
            }
        }
    }
}
