package chat.schildi.revenge

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import chat.schildi.revenge.actions.KeyboardActionHandler
import chat.schildi.resources.ComposableStringHolder
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.serialization.Serializable
import kotlinx.serialization.Transient
import kotlin.uuid.Uuid

enum class NavigationPreference {
    AUTO,
    REPLACE,
    // Same vs new tasks are currently just for Android specifics
    NEW_WINDOW_SAME_TASK,
    NEW_WINDOW_NEW_TASK,
}

interface DestinationStateHolder {

    val state: StateFlow<DestinationState>

    /**
     * Only use with no longer elsewhere used DestinationState!
     * Useful for moving nested destinations out, e.g. unsplit action
     */
    fun replaceWith(destinationState: DestinationState)
    fun publishTitle(titleOverride: ComposableStringHolder?, verifyDestination: (Destination) -> Boolean)
    /** @return true if navigated within the current window, false if opened in a new one */
    fun navigate(
        destination: Destination,
        preference: NavigationPreference = NavigationPreference.AUTO,
        invalidateHolderId: Boolean = false,
        initialTitle: ComposableStringHolder? = null,
    ): Boolean
    fun closeScreen(keyHandler: KeyboardActionHandler): Boolean
    fun isNavigationDestinationApplicable(destination: Destination): Boolean

    companion object {
        fun forInitialDestination(
            destination: Destination,
            initialTitle: ComposableStringHolder? = null,
        ): DestinationStateHolder {
            return DefaultDestinationStateHolder(
                DestinationState(
                    Uuid.random(),
                    destination,
                    initialTitle,
                ),
            )
        }
    }
}

class DefaultDestinationStateHolder(
    initialDestination: DestinationState,
) : DestinationStateHolder {
    private val _state = MutableStateFlow(initialDestination)
    override val state = _state.asStateFlow()

    override fun navigate(
        destination: Destination,
        preference: NavigationPreference,
        invalidateHolderId: Boolean,
        initialTitle: ComposableStringHolder?,
    ): Boolean {
        return when (preference) {
            NavigationPreference.REPLACE -> {
                navigateThis(destination, invalidateHolderId)
                true
            }
            NavigationPreference.NEW_WINDOW_SAME_TASK -> {
                UiState.openWindow(destination, false, initialTitle)
                false
            }
            NavigationPreference.NEW_WINDOW_NEW_TASK -> {
                UiState.openWindow(destination, true, initialTitle)
                false
            }
            NavigationPreference.AUTO -> {
                val currentCategory = state.value.destination.category
                when {
                    currentCategory == DestinationCategory.WILDCARD ||
                    currentCategory == destination.category -> {
                        navigateThis(destination, invalidateHolderId)
                        true
                    }
                    else -> {
                        UiState.openWindow(destination, false, initialTitle)
                        false
                    }
                }
            }
        }
    }

    private fun navigateThis(
        destination: Destination,
        invalidateHolderId: Boolean = false,
    ) {
        val holderId = if (invalidateHolderId) Uuid.random() else null
        _state.update {
            DestinationState(
                holderId = holderId ?: it.holderId,
                destination = destination,
            )
        }
    }

    /**
     * Only use with no longer elsewhere used DestinationState!
     * Useful for moving nested destinations out, e.g. unsplit action
     */
    override fun replaceWith(destinationState: DestinationState) {
        _state.value = destinationState
    }

    override fun closeScreen(keyHandler: KeyboardActionHandler) = keyHandler.closeCurrentScreen()

    override fun publishTitle(titleOverride: ComposableStringHolder?, verifyDestination: (Destination) -> Boolean) {
        _state.update {
            if (verifyDestination(it.destination)) {
                it.copy(titleOverride = titleOverride)
            } else {
                it
            }
        }
    }

    override fun isNavigationDestinationApplicable(destination: Destination) =
        state.value.destination != destination
}

@Serializable
data class DestinationState(
    // Mutable ID allows moving destinations around, e.g. when entering split screen
    val holderId: Uuid,
    val destination: Destination,
    @Transient
    val titleOverride: ComposableStringHolder? = null,
)

val LocalDestinationState = compositionLocalOf<DestinationStateHolder?> { null }

@Composable
fun publishTitle(provider: TitleProvider) {
    val destinationState = LocalDestinationState.current
    val title = provider.windowTitle.collectAsState().value
    LaunchedEffect(title, provider) {
        if (title == null) return@LaunchedEffect
        destinationState?.publishTitle(title, provider::verifyDestination)
    }
}
