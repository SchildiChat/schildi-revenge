package chat.schildi.revenge.compose.search

import androidx.compose.runtime.compositionLocalOf
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.model.UserSearchProvider
import shire.res.generated.resources.Res
import shire.res.generated.resources.hint_search

val LocalSearchProvider = compositionLocalOf<SearchProvider?> { null }

interface SearchProvider {
    val searchHint: ComposableStringHolder
        get() = Res.string.hint_search.toStringHolder()
    val userSearchProvider: UserSearchProvider?
        get() = null

    fun onSearchType(query: String)
    fun onSearchEnter(query: String)
    fun onSearchCleared()
}
