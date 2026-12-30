package chat.schildi.revenge.compose.destination.inbox

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonSearch
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.style.TextOverflow
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.actions.hierarchicalKeyboardActionProvider
import chat.schildi.revenge.actions.plainTextCopyActionWithUserId
import chat.schildi.revenge.compose.components.ComposeSessionScope
import chat.schildi.revenge.compose.components.EmptyListScreen
import chat.schildi.revenge.compose.destination.conversation.userlist.UserListRow
import chat.schildi.revenge.compose.destination.conversation.virtual.PagingIndicator
import chat.schildi.revenge.model.ActiveInboxAccount
import chat.schildi.revenge.model.UserActionProvider
import chat.schildi.revenge.model.UserSearchProvider
import chat.schildi.revenge.model.UserSearchResult
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.user.MatrixUser
import kotlinx.collections.immutable.ImmutableMap
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.empty_screen_placeholder_search_users
import shire.res.generated.resources.hint_via

@Composable
fun InboxUserSearchResults(
    userSearchProvider: UserSearchProvider,
    searchQuery: String,
    listState: LazyListState,
    needsAccountDisambiguation: Boolean,
    accounts: ImmutableMap<SessionId, ActiveInboxAccount>?,
    modifier: Modifier = Modifier,
) {
    val searchState = userSearchProvider.state.collectAsState().value
    if (searchState?.results.isNullOrEmpty()) {
        EmptyListScreen(
            title = Res.string.empty_screen_placeholder_search_users.toStringHolder(),
            icon = rememberVectorPainter(Icons.Default.PersonSearch),
            isSearching = searchQuery.isNotBlank(),
            isSearchInProgress = searchState == null || searchState.isLoading || searchState.searchTerm != searchQuery,
            modifier = modifier,
        )
    } else {
        LazyColumn(
            modifier = modifier,
            state = listState,
            contentPadding = WindowInsets.navigationBars
                .only(WindowInsetsSides.Bottom)
                .asPaddingValues(),
        ) {
            items(
                searchState.results,
                key = { result ->
                    Pair(result.sessionId, result.userId)
                },
            ) { result ->
                InboxUserSearchRow(
                    result = result,
                    user = remember(accounts) { accounts?.get(result.sessionId)?.user },
                    needsAccountDisambiguation = needsAccountDisambiguation,
                )
            }
            if (searchState.isLoading) {
                item {
                    PagingIndicator(Modifier.padding(vertical = Dimens.windowPadding))
                }
            }
        }
    }
}

@Composable
private fun InboxUserSearchRow(
    result: UserSearchResult,
    user: MatrixUser?,
    needsAccountDisambiguation: Boolean,
    modifier: Modifier = Modifier,
) {
    ComposeSessionScope(result.sessionId) {
        val userActionProvider = remember(result.sessionId, result.userId) {
            UserActionProvider(result.sessionId, result.userId, roomId = null)
        }
        UserListRow(
            item = result,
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
