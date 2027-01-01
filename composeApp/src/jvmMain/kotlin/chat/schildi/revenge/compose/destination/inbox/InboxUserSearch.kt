package chat.schildi.revenge.compose.destination.inbox

import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.actions.hierarchicalKeyboardActionProvider
import chat.schildi.revenge.actions.plainTextCopyActionWithUserId
import chat.schildi.revenge.compose.components.ComposeSessionScope
import chat.schildi.revenge.compose.components.ContextMenuActionEntry
import chat.schildi.revenge.compose.components.KeyboardShortcutHighlightStrategy
import chat.schildi.revenge.compose.components.WithContextMenu
import chat.schildi.revenge.compose.components.keyboardShortcutFromIndex
import chat.schildi.revenge.compose.destination.conversation.userlist.UserListRow
import chat.schildi.revenge.compose.destination.conversation.userlist.UserSearchResults
import chat.schildi.revenge.compose.focus.rememberFocusId
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.config.keybindings.DestinationEnum
import chat.schildi.revenge.model.ActiveInboxAccount
import chat.schildi.revenge.model.InboxAccount
import chat.schildi.revenge.model.InboxViewModel
import chat.schildi.revenge.model.UserSearchResult
import co.touchlab.kermit.Logger
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.user.MatrixUser
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_view_as
import shire.res.generated.resources.hint_via

@Composable
fun InboxUserSearchResults(
    viewModel: InboxViewModel,
    searchQuery: String,
    listState: LazyListState,
    needsAccountDisambiguation: Boolean,
    accounts: ImmutableMap<SessionId, ActiveInboxAccount>?,
    accountsSorted: ImmutableList<InboxAccount>?,
    modifier: Modifier = Modifier,
) {
    UserSearchResults(
        searchState = viewModel.userSearchProvider.state.collectAsState().value,
        searchQuery = searchQuery,
        listState = listState,
        key = { Pair(it.sessionId, it.userId) },
        modifier = modifier,
    ) { result ->
        InboxUserSearchRow(
            viewModel = viewModel,
            result = result,
            user = remember(accounts) { accounts?.get(result.sessionId)?.user },
            needsAccountDisambiguation = needsAccountDisambiguation,
            accountsSorted = accountsSorted,
        )
    }
}

@Composable
private fun InboxUserSearchRow(
    viewModel: InboxViewModel,
    result: UserSearchResult,
    user: MatrixUser?,
    needsAccountDisambiguation: Boolean,
    accountsSorted: ImmutableList<InboxAccount>?,
    modifier: Modifier = Modifier,
) {
    ComposeSessionScope(result.sessionId) {
        val userActionProvider = remember(viewModel, result.sessionId, result.userId) {
            viewModel.getKeyboardActionProviderForUser(result.sessionId, result.userId)
        }
        val focusId = rememberFocusId()
        val contextMenu = remember(accountsSorted) {
            if (accountsSorted == null || accountsSorted.size <= 1) {
                persistentListOf()
            } else {
                accountsSorted.mapIndexed { index, account ->
                    ContextMenuActionEntry(
                        title = Res.string.action_view_as.toStringHolder(account.sessionId.value.toStringHolder()),
                        action = Action.Navigation.NavigateAuto,
                        actionArgs = persistentListOf(DestinationEnum.UserDetails.destName, account.sessionId.value, result.sessionId.value),
                        keyboardShortcut = index.keyboardShortcutFromIndex(),
                        keyboardShortcutHighlightStrategy = KeyboardShortcutHighlightStrategy.APPEND,
                        enabled = account is ActiveInboxAccount,
                    )
                }.toPersistentList()
            }
        }
        WithContextMenu(focusId, contextMenu) { openContextMenu ->
            UserListRow(
                item = result,
                focusId = focusId,
                actionProvider = actionProvider(
                    keyActions = userActionProvider.hierarchicalKeyboardActionProvider(),
                    copyActions = plainTextCopyActionWithUserId(result.userId) { result.displayName },
                    primaryAction = InteractionAction.Navigate {
                        Destination.UserDetails(
                            sessionId = result.sessionId,
                            userId = result.userId,
                            roomId = null,
                        )
                    },
                    secondaryAction = openContextMenu,
                ),
                modifier = modifier,
                avatarBadge = {
                    if (user != null && needsAccountDisambiguation) {
                        AccountAvatarBadge(user, Modifier.align(Alignment.BottomStart))
                    }
                },
                supportingContent = {
                    if (needsAccountDisambiguation) {
                        Text(
                            stringResource(Res.string.hint_via, result.sessionId.value),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                },
            )
        }
    }
}
