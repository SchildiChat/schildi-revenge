package chat.schildi.revenge.config.keybindings

import androidx.compose.ui.input.key.Key
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class Binding<A : Action>(
    @SerialName("key")
    val rawKey: KeyMapped,
    val shift: Boolean = false,
    val alt: Boolean = false,
    val ctrl: Boolean = false,
    val chain: Boolean = false,
    val unlessVirtual: Boolean = false,
    val action: A,
    val args: List<String> = emptyList(),
    val destinations: List<String> = emptyList(),
    val notDestinations: List<String> = emptyList(),
) {
    val key: Key
        get() = rawKey.key
    val trigger: KeyTrigger
        get() = KeyTrigger(
            rawKey = rawKey,
            shift = shift,
            alt = alt,
            ctrl = ctrl,
            virtual = if (unlessVirtual) false else null,
        )
}

// Just the information necessary to find out *whether* an action should be triggered.
// Can also be used to find duplicates via structural equality.
data class KeyTrigger(
    val rawKey: KeyMapped,
    val shift: Boolean,
    val alt: Boolean,
    val ctrl: Boolean,
    val virtual: Boolean?,
) {
    val anyModifier: Boolean
        get() = shift || alt || ctrl

    fun fulfills(other: KeyTrigger): Boolean {
        return rawKey == other.rawKey &&
                shift == other.shift &&
                alt == other.alt &&
                ctrl == other.ctrl &&
                (virtual == other.virtual || virtual == null || other.virtual == null)
    }
}
