package chat.schildi.revenge

import android.app.Application
import androidx.emoji2.text.EmojiCompat
import ca.gosyer.appdirs.impl.attachAppDirs
import chat.schildi.revenge.glue.AndroidSyncOrchestrationAppStateProvider
import chat.schildi.revenge.model.DraftRepo
import chat.schildi.revenge.notification.AndroidNotifier
import chat.schildi.revenge.preferences.RevengePrefs
import chat.schildi.revenge.push.AndroidPushRegistrationHandler
import chat.schildi.revenge.util.ExternalViewCache
import chat.schildi.revenge.util.filepicker.ComposerAttachmentCache
import co.touchlab.kermit.Logger
import co.touchlab.kermit.platformLogWriter
import io.element.android.libraries.core.extensions.runCatchingExceptions
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import org.matrix.rustcomponents.sdk.LogLevel
import org.matrix.rustcomponents.sdk.TracingConfiguration
import org.matrix.rustcomponents.sdk.initPlatform
import kotlin.system.exitProcess

class RevengeApplication : Application() {
    companion object {
        lateinit var instance: RevengeApplication
            private set
    }

    override fun onCreate() {
        super.onCreate()
        instance = this
        attachAppDirs()
        Logger.setLogWriters(
            platformLogWriter(),
            createAppFileLogWriter(),
        )

        // Init the SDK with the Android Context, so it can be used with rustls and other Android specific features
        runCatchingExceptions {
            org.matrix.rustsdk.Android.init(this)
        }.onFailure {
            Logger.withTag("PlatformInitializer").e("Failed to init the SDK with an Android Context. The app probably won't work properly.", it)
        }

        val systemExceptionHandler = Thread.getDefaultUncaughtExceptionHandler()
        Thread.setDefaultUncaughtExceptionHandler { thread, error ->
            try {
                logUncaughtException(thread, error)
            } finally {
                systemExceptionHandler?.uncaughtException(thread, error) ?: exitProcess(1)
            }
        }
        logProcessStarted()

        EmojiCompat.init(this)

        val initScope = ScCoroutines.scope(Dispatchers.IO, "AppInit")
        DraftRepo.startPersistence()
        ComposerAttachmentCache.clearAsync(initScope)
        ExternalViewCache.clearAsync(initScope)
        AndroidSyncOrchestrationAppStateProvider.start(this)
        initPlatform(
            config = TracingConfiguration(
                logLevel = LogLevel.DEBUG,
                traceLogPacks = emptyList(),
                extraTargets = emptyList(),
                writeToStdoutOrSystem = BuildInfo.DEBUG,
                writeToFiles = createSdkTracingFileConfiguration(),
            ),
            useLightweightTokioRuntime = false,
        )

        initScope.launch {
            RevengePrefs.prefetch()
        }
        initScope.launch {
            AndroidNotifier.launchCreateNotificationChannelsLoop(initScope, this@RevengeApplication)
        }
        AndroidPushRegistrationHandler.launch()
    }
}
