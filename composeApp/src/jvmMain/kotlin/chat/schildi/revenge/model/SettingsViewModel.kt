package chat.schildi.revenge.model

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import chat.schildi.lib.preferences.AbstractScPref
import chat.schildi.lib.preferences.ScPrefContainer
import chat.schildi.lib.preferences.ScPrefFilter
import chat.schildi.lib.preferences.ScPrefScreen
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.lib.preferences.filteredBy
import chat.schildi.lib.preferences.findPreferenceContainer
import chat.schildi.revenge.preferences.hasDirectChild
import chat.schildi.revenge.Destination
import chat.schildi.revenge.TitleProvider
import chat.schildi.revenge.compose.search.SearchProvider
import chat.schildi.resources.toStringHolder
import co.touchlab.kermit.Logger
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import org.jetbrains.compose.resources.getString

data class PrefScreenState(
    val prefScreen: ScPrefContainer,
    val searchQuery: String? = null,
)

class SettingsViewModel(
    rootPreferenceCategory: String? = null
) : ViewModel(), SearchProvider, TitleProvider {
    private val log = Logger.withTag("SettingsViewModel")

    private val rootPrefs: ScPrefContainer = if (rootPreferenceCategory != null) {
        ScPrefs.rootPrefs.findPreferenceContainer { it.sKey == rootPreferenceCategory }
            ?: run {
                log.e("Did not find initial preference category $rootPreferenceCategory")
                ScPrefs.rootPrefs
            }
    } else {
        ScPrefs.rootPrefs
    }

    private val rootPreferenceKey = rootPrefs.sKey
    val isRootPreferences = rootPrefs == ScPrefs.rootPrefs

    val parentPreferenceKey = if (isRootPreferences) {
        null
    } else {
        ScPrefs.rootPrefs.findPreferenceContainer { pref ->
            pref.hasDirectChild(
                allowedIntermediate = { it !is ScPrefScreen },
            ) {
                (it as? ScPrefContainer)?.sKey == rootPreferenceKey
            }
        }?.sKey
    }

    override val windowTitle = MutableStateFlow(rootPrefs.titleRes.toStringHolder()).asStateFlow()
    override fun verifyDestination(destination: Destination) =
        (destination is Destination.Settings) ||
                (destination as? Destination.SettingsPane)?.rootPreferenceCategory == rootPrefs.sKey

    private val searchQuery = MutableStateFlow<String?>(null)
    val prefScreen = searchQuery.map { query ->
        val pref = if (query.isNullOrBlank()) {
            rootPrefs
        } else {
            val lowerQuery = query.lowercase()
            suspend fun prefLookupMatches(pref: AbstractScPref): Boolean {
                val title = getString(pref.titleRes).lowercase()
                val summary = pref.summaryRes?.let { getString(it) }?.lowercase() ?: ""
                return title.contains(lowerQuery) || summary.contains(lowerQuery)
            }
            val filter = ScPrefFilter(
                // Include SC prefs that match
                predicate = ::prefLookupMatches,
                // Include pref categories in full that match
                prePredicate = ::prefLookupMatches,
                // Hide aux prefs while searching
                viewOnlyPredicate = { false },
            )
            rootPrefs.filteredBy(filter)
        }
        PrefScreenState(
            prefScreen = pref,
            searchQuery = query,
        )
    }.flowOn(Dispatchers.IO)
        .stateIn(viewModelScope, SharingStarted.Lazily, PrefScreenState(rootPrefs))

    override fun onSearchType(query: String) {
        searchQuery.value = query
    }

    override fun onSearchEnter(query: String) {
        searchQuery.value = query
    }

    override fun onSearchCleared() {
        searchQuery.value = null
    }

    companion object {
        fun factory(
            rootPreferenceCategory: String? = null,
        ) = viewModelFactory {
            initializer {
                SettingsViewModel(rootPreferenceCategory)
            }
        }
    }
}
