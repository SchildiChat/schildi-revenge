package chat.schildi.matrixsdk

import chat.schildi.lib.preferences.ScPreferencesStore
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.lib.preferences.safeLookup
import kotlinx.coroutines.flow.first
import java.util.concurrent.atomic.AtomicReference

data class ClientCreationSettings(
    val sqlitePoolLimit: UInt,
    val enableAutomaticBackPagination: Boolean,
    val threadedUnreadCounts: Boolean,
    val errorSendOnUnverifiedDevice: Boolean,
)

fun ScPreferencesStore.clientCreationSettingsFlow() = combinedSettingFlow { lookup ->
    ClientCreationSettings(
        sqlitePoolLimit = ScPrefs.SDK_SQLITE_MAX_POOL_SIZE.safeLookup(lookup).toUInt(),
        enableAutomaticBackPagination = ScPrefs.AUTOMATIC_BACK_PAGINATION.safeLookup(lookup),
        threadedUnreadCounts = ScPrefs.THREADED_UNREAD_COUNTS.safeLookup(lookup),
        errorSendOnUnverifiedDevice = ScPrefs.ERROR_SEND_ON_UNVERIFIED_DEVICE.safeLookup(lookup),
    )
}

object StaticRevengeSdkConfig {
    private val settings = AtomicReference<ClientCreationSettings?>()

    val clientCreationSettings: ClientCreationSettings? get() = settings.get()

    internal fun requireClientCreationSettings(): ClientCreationSettings = checkNotNull(clientCreationSettings) {
        "Client creation settings must be loaded before constructing builders"
    }

    fun applyClientCreationSettings(value: ClientCreationSettings) {
        settings.set(value)
    }

    suspend fun getOrLoad(preferences: ScPreferencesStore): ClientCreationSettings {
        settings.get()?.let { return it }
        val loaded = preferences.clientCreationSettingsFlow().first()
        return if (settings.compareAndSet(null, loaded)) loaded else requireClientCreationSettings()
    }
}
