package chat.schildi.revenge.compose.search

import androidx.compose.runtime.compositionLocalOf
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.toStringHolder
import shire.res.generated.resources.Res
import shire.res.generated.resources.hint_search

val LocalSearchProvider = compositionLocalOf<SearchProvider?> { null }

interface SearchProvider {
    val searchHint: ComposableStringHolder
        get() = Res.string.hint_search.toStringHolder()
    val nestedSearchProviders: List<SearchProvider>
        get() = emptyList()

    fun onSearchType(query: String)
    fun onSearchEnter(query: String)
    fun onSearchCleared()
}

fun SearchProvider.isOrContains(other: SearchProvider) = this == other || other in nestedSearchProviders
