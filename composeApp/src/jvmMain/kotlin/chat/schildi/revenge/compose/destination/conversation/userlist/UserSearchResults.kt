package chat.schildi.revenge.compose.destination.conversation.userlist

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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.compose.components.EmptyListScreen
import chat.schildi.revenge.compose.destination.conversation.virtual.PagingIndicator
import chat.schildi.revenge.model.UserSearchState
import chat.schildi.revenge.model.userlist.UserListItem
import shire.res.generated.resources.Res
import shire.res.generated.resources.empty_screen_placeholder_search_users

@Composable
fun <T : UserListItem>UserSearchResults(
    searchState: UserSearchState<T>?,
    searchQuery: String,
    listState: LazyListState,
    key: (T) -> Any,
    modifier: Modifier = Modifier,
    entry: @Composable (T) -> Unit,
) {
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
                key = key,
            ) { result ->
                entry(result)
            }
            if (searchState.isLoading) {
                item {
                    PagingIndicator(Modifier.padding(vertical = Dimens.windowPadding))
                }
            }
        }
    }
}
