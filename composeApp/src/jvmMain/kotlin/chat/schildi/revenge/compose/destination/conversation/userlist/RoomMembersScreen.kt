package chat.schildi.revenge.compose.destination.conversation.userlist

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.schildi.revenge.Destination
import chat.schildi.revenge.LocalDestinationState
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.actions.LocalKeyboardActionHandler
import chat.schildi.revenge.actions.LocalKeyboardActionProvider
import chat.schildi.revenge.actions.LocalListActionProvider
import chat.schildi.revenge.actions.LocalRoomContextSuggestionsProvider
import chat.schildi.revenge.actions.LocalUserIdSuggestionsProvider
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.actions.hierarchicalKeyboardActionProvider
import chat.schildi.revenge.actions.rememberListActions
import chat.schildi.revenge.compose.components.EmptyListScreen
import chat.schildi.revenge.compose.components.TopNavigationIcon
import chat.schildi.revenge.compose.components.rememberLazyListStateKeyed
import chat.schildi.revenge.compose.focus.FocusContainer
import chat.schildi.revenge.compose.focus.keyFocusable
import chat.schildi.revenge.compose.focus.rememberFocusId
import chat.schildi.revenge.compose.search.LocalSearchProvider
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.model.userlist.RoomMemberListViewModel
import chat.schildi.revenge.publishTitle
import chat.schildi.revenge.viewModelKey
import org.jetbrains.compose.resources.pluralStringResource
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_invite_users
import shire.res.generated.resources.empty_screen_placeholder_room_members
import shire.res.generated.resources.room_members_title_loaded
import shire.res.generated.resources.room_members_title_loading

@Composable
fun RoomMembersScreen(
    destination: Destination.RoomMembers,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
) {
    val viewModel: RoomMemberListViewModel =
        viewModel(
            key = viewModelKey(destination),
            factory = RoomMemberListViewModel.factory(destination.sessionId, destination.roomId),
        )
    publishTitle(viewModel)

    val listState = rememberLazyListState()
    val userSearchQuery = LocalKeyboardActionHandler.current.searchQueryForDestination(viewModel.userSearchProvider)
    val userSearchListState = rememberLazyListStateKeyed(destination, userSearchQuery)
    val listAction = rememberListActions(if (userSearchQuery == null) listState else userSearchListState)
    FocusContainer(
        LocalSearchProvider provides viewModel,
        LocalUserIdSuggestionsProvider provides viewModel,
        LocalRoomContextSuggestionsProvider provides viewModel.roomContextSuggestionsProvider,
        LocalKeyboardActionProvider provides viewModel.actionProvider.hierarchicalKeyboardActionProvider(),
        LocalListActionProvider provides listAction,
        role = FocusRole.DESTINATION_ROOT_CONTAINER,
        modifier = modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        ).fillMaxSize(),
    ) {
        val membersState = viewModel.entries.collectAsState(null).value
        val members = membersState?.items
        val permissions = viewModel.roomPermissions.collectAsState().value
        Column(contentModifier.fillMaxSize()) {
            ConversationDetailsTopNavigation(
                if (members == null)
                    stringResource(Res.string.room_members_title_loading)
                else
                    pluralStringResource(Res.plurals.room_members_title_loaded, members.size, members.size)
            ) {
                if (permissions?.canInvite == true) {
                    InviteUsersIcon()
                }
            }
            if (userSearchQuery != null) {
                UserSearchResults(
                    searchState = viewModel.userSearchState.collectAsState().value,
                    searchQuery = userSearchQuery,
                    listState = userSearchListState,
                    key = { it.userId },
                    modifier = Modifier.fillMaxWidth().weight(1f),
                ) { item ->
                    RoomMemberRow(
                        item = item,
                        viewModel = viewModel,
                        permissions = permissions,
                        showJoined = true,
                    )
                }
            } else if (members.isNullOrEmpty()) {
                EmptyListScreen(
                    title = Res.string.empty_screen_placeholder_room_members.toStringHolder(),
                    icon = rememberVectorPainter(Icons.Default.Groups),
                    renderedSearchTerm = membersState?.searchTerm,
                    isLoading = members == null,
                    loadState = viewModel.loadState,
                    modifier = Modifier.fillMaxWidth().weight(1f),
                )
            } else {
                LazyColumn(
                    Modifier.fillMaxWidth().weight(1f),
                    state = listState,
                    contentPadding = WindowInsets.navigationBars
                        .only(WindowInsetsSides.Bottom)
                        .asPaddingValues(),
                ) {
                    items(
                        members,
                        key = { item ->
                            item.userId
                        },
                    ) { roomMember ->
                        RoomMemberRow(
                            item = roomMember,
                            viewModel = viewModel,
                            permissions = permissions,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun InviteUsersIcon() {
    val keyHandler = LocalKeyboardActionHandler.current
    val destinationState = LocalDestinationState.current
    val focusId = rememberFocusId()
    val action = InteractionAction.HandleAction(focusId, Action.Global.SearchUsers)
    TopNavigationIcon(
        Icons.Default.PersonAdd,
        stringResource(Res.string.action_invite_users),
        modifier = Modifier.keyFocusable(
            FocusRole.SHADOW_ITEM,
            id = focusId,
            actionProvider = actionProvider(primaryAction = action),
            addClickListener = false,
        ),
    ) {
        keyHandler.executeAction(action, destinationState)
    }
}
