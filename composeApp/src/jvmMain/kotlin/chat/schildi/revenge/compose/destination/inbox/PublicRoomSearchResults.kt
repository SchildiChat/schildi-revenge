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
import androidx.compose.material.icons.filled.Public
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.AnnotatedString
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.actions.buildNavigationActionProvider
import chat.schildi.revenge.actions.hierarchicalKeyboardActionProvider
import chat.schildi.revenge.actions.orActionInapplicable
import chat.schildi.revenge.actions.plainTextCopyAction
import chat.schildi.revenge.compose.components.ComposeSessionScope
import chat.schildi.revenge.compose.components.ContextMenuCallbackEntry
import chat.schildi.revenge.compose.components.DiscoverableRoomRow
import chat.schildi.revenge.compose.components.EmptyListScreen
import chat.schildi.revenge.compose.components.KeyboardShortcutHighlightStrategy
import chat.schildi.revenge.compose.components.WithContextMenu
import chat.schildi.revenge.compose.components.keyboardShortcutFromIndex
import chat.schildi.revenge.compose.destination.conversation.virtual.PagingIndicator
import chat.schildi.revenge.compose.focus.rememberFocusId
import chat.schildi.revenge.model.ActiveInboxAccount
import chat.schildi.revenge.model.InboxAccount
import chat.schildi.revenge.model.InboxViewModel
import chat.schildi.revenge.model.PublicRoomSearchResult
import chat.schildi.revenge.model.ScopedRoomKey
import chat.schildi.revenge.model.ScopedRoomSummary
import chat.schildi.revenge.plaintext.RoomMembershipFormat
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.roomlist.RoomSummary
import io.element.android.libraries.matrix.api.user.MatrixUser
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_view_as
import shire.res.generated.resources.empty_screen_placeholder_public_rooms
import shire.res.generated.resources.empty_screen_placeholder_public_rooms_failed
import shire.res.generated.resources.hint_via
import shire.res.generated.resources.room_members_title_loaded

@Composable
fun PublicRoomSearchResults(
    viewModel: InboxViewModel,
    searchQuery: String,
    listState: LazyListState,
    needsAccountDisambiguation: Boolean,
    accounts: ImmutableMap<SessionId, ActiveInboxAccount>?,
    accountsSorted: ImmutableList<InboxAccount>?,
    modifier: Modifier = Modifier,
) {
    val searchState = viewModel.publicRoomSearchProvider.state.collectAsState().value
        ?.takeIf { it.searchTerm == searchQuery }
    val isSearchInProgress = searchState == null || searchState.isLoading
    if (searchState?.results.isNullOrEmpty()) {
        if (!isSearchInProgress && searchState.hasFailures) {
            EmptyListScreen(
                title = Res.string.empty_screen_placeholder_public_rooms_failed.toStringHolder(),
                icon = rememberVectorPainter(Icons.Default.Public),
                modifier = modifier,
            )
        } else {
            EmptyListScreen(
                title = Res.string.empty_screen_placeholder_public_rooms.toStringHolder(),
                icon = rememberVectorPainter(Icons.Default.Public),
                isSearching = searchQuery.isNotBlank(),
                isSearchInProgress = isSearchInProgress,
                isLoading = isSearchInProgress,
                modifier = modifier,
            )
        }
    } else {
        val roomsByRoomId = viewModel.roomsByRoomId.collectAsState().value
        val spaceSummariesByKey = viewModel.spaceSummariesByKey.collectAsState().value
        LazyColumn(
            modifier = modifier,
            state = listState,
            contentPadding = WindowInsets.navigationBars
                .only(WindowInsetsSides.Bottom)
                .asPaddingValues(),
        ) {
            items(
                searchState.results,
                key = { Pair(it.sessionId, it.roomId) },
            ) { result ->
                PublicRoomSearchRow(
                    viewModel = viewModel,
                    result = result,
                    membership = result.findCurrentUserMembership(roomsByRoomId, spaceSummariesByKey),
                    user = remember(accounts) { accounts?.get(result.sessionId)?.user },
                    needsAccountDisambiguation = needsAccountDisambiguation,
                    accountsSorted = accountsSorted,
                )
            }
            if (searchState.isLoading) {
                item {
                    PagingIndicator(Modifier.padding(vertical = Dimens.windowPadding))
                }
            }
        }
        LaunchedEffect(listState, searchState) {
            if (!searchState.canLoadMore) {
                return@LaunchedEffect
            }
            snapshotFlow {
                listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index
            }.collect { lastVisibleIndex ->
                if (lastVisibleIndex != null && lastVisibleIndex >= searchState.results.size - 3) {
                    viewModel.publicRoomSearchProvider.loadMore()
                }
            }
        }
    }
}

@Composable
private fun PublicRoomSearchRow(
    viewModel: InboxViewModel,
    result: PublicRoomSearchResult,
    membership: CurrentUserMembership?,
    user: MatrixUser?,
    needsAccountDisambiguation: Boolean,
    accountsSorted: ImmutableList<InboxAccount>?,
    modifier: Modifier = Modifier,
) {
    ComposeSessionScope(result.sessionId) {
        val isJoined = membership == CurrentUserMembership.JOINED
        val roomActionProvider = remember(viewModel, result, membership) {
            viewModel.getKeyboardActionProviderForRoom(
                sessionId = result.sessionId,
                roomId = result.roomId,
                isInvite = membership == CurrentUserMembership.INVITED,
                isJoined = isJoined,
                alias = result.alias,
            )
        }
        val focusId = rememberFocusId()
        val contextMenu = remember(result, accountsSorted) {
            if (accountsSorted == null || accountsSorted.size <= 1) {
                persistentListOf()
            } else {
                accountsSorted.mapIndexed { index, account ->
                    ContextMenuCallbackEntry(
                        title = Res.string.action_view_as.toStringHolder(account.sessionId.value.toStringHolder()),
                        action = { context ->
                            context.executeAction(
                                InteractionAction.Navigate {
                                    result.toDestination(account.sessionId, preferOpenAtUnread = null)
                                }
                            ).orActionInapplicable()
                        },
                        keyboardShortcut = index.keyboardShortcutFromIndex(),
                        keyboardShortcutHighlightStrategy = KeyboardShortcutHighlightStrategy.APPEND,
                        enabled = account is ActiveInboxAccount,
                    )
                }.toPersistentList()
            }
        }
        WithContextMenu(focusId, contextMenu) { openContextMenu ->
            DiscoverableRoomRow(
                displayName = result.displayName,
                avatarUrl = result.avatarUrl,
                description = result.topic?.let { AnnotatedString(it.trim()) },
                focusId = focusId,
                actionProvider = buildNavigationActionProvider(
                    keyActions = roomActionProvider.hierarchicalKeyboardActionProvider(),
                    secondaryAction = openContextMenu,
                    copyActions = plainTextCopyAction { result.displayName },
                ) {
                    result.toDestination(result.sessionId, preferOpenAtUnread = if (isJoined) null else false)
                },
                modifier = modifier,
                avatarBadge = {
                    if (user != null && needsAccountDisambiguation) {
                        AccountAvatarBadge(user, Modifier.align(Alignment.BottomStart))
                    }
                },
                supportingContent = {
                    Text(
                        listOfNotNull(
                            pluralStringResource(
                                Res.plurals.room_members_title_loaded,
                                result.numberOfMembers.toInt(),
                                result.numberOfMembers,
                            ),
                            stringResource(Res.string.hint_via, result.sessionId.value).takeIf { needsAccountDisambiguation },
                        ).joinToString(" · "),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                },
                trailingContent = {
                    if (membership != null) {
                        Text(
                            text = RoomMembershipFormat.formatRoomMembership(membership).render(),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                },
            )
        }
    }
}

private fun PublicRoomSearchResult.toDestination(
    sessionId: SessionId,
    preferOpenAtUnread: Boolean?,
) = Destination.Conversation(
    sessionId,
    roomId,
    alias = alias,
    joinServerNames = listOfNotNull(this.sessionId.domainName).takeIf { alias == null },
    allowRoomTypeBasedReNavigation = true,
    preferOpenAtUnread = preferOpenAtUnread,
)

private fun PublicRoomSearchResult.findCurrentUserMembership(
    roomsByRoomId: Map<RoomId, List<ScopedRoomSummary>>,
    spaceSummariesByKey: Map<ScopedRoomKey, RoomSummary>,
): CurrentUserMembership? {
    val summary = roomsByRoomId[roomId]?.find { it.sessionId == sessionId }?.summary
        ?: spaceSummariesByKey[ScopedRoomKey(sessionId, roomId)]
    return summary?.info?.currentUserMembership
}
