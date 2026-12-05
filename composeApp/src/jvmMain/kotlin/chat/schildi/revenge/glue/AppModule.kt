package chat.schildi.revenge.glue

import android.content.Context
import chat.schildi.lib.preferences.ScPreferencesStore
import chat.schildi.revenge.BuildInfo
import chat.schildi.revenge.ScCoroutines
import chat.schildi.revenge.config.ScAppDirs
import chat.schildi.revenge.preferences.RevengePrefs
import dev.zacsweers.metro.AppScope
import dev.zacsweers.metro.BindingContainer
import dev.zacsweers.metro.ContributesTo
import dev.zacsweers.metro.Provides
import dev.zacsweers.metro.SingleIn
import io.element.android.libraries.core.coroutine.CoroutineDispatchers
import io.element.android.libraries.core.meta.BuildMeta
import io.element.android.libraries.core.meta.BuildType
import io.element.android.libraries.di.CacheDirectory
import io.element.android.libraries.di.SessionsCacheDirectory
import io.element.android.libraries.di.SessionsFilesDirectory
import io.element.android.libraries.di.annotations.AppCoroutineScope
import io.element.android.libraries.matrix.api.auth.OAuthRedirectUrlProvider
import io.element.android.libraries.matrix.impl.proxy.ProxyProvider
import io.element.android.libraries.network.useragent.UserAgentProvider
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import okhttp3.Interceptor
import okhttp3.OkHttpClient
import org.matrix.rustcomponents.sdk.HttpSettings
import org.matrix.rustcomponents.sdk.RequestConfig
import java.io.File

val RevengeOkHttpClient = OkHttpClient.Builder().apply {
    addInterceptor(
        Interceptor { chain ->
            chain.proceed(
                chain.request()
                    .newBuilder()
                    .header("User-Agent", "SchildiChat Revenge $platformVersionName")
                    .build()
            )
        }
    )
}.build()

@BindingContainer
@ContributesTo(AppScope::class)
object AppModule {
    val okHttpClient = RevengeOkHttpClient

    @Provides
    @SessionsFilesDirectory
    fun providesSessionsFilesDirectory(context: Context): File {
        return File(ScAppDirs.getUserDataDir(), "sessions")
    }

    @Provides
    @CacheDirectory
    fun providesCacheDirectory(): File {
        return File(ScAppDirs.getUserCacheDir(), "sdkCache")
    }

    @Provides
    @SessionsCacheDirectory
    fun providesSessionsCacheDirectory(@CacheDirectory cacheDirectory: File): File {
        // TODO follow same migration as upstream, to switch to dedicated subdir?
        //return File(cacheDirectory, "sessions")
        return cacheDirectory
    }

    @Provides
    @SingleIn(AppScope::class)
    fun providesBuildMeta(): BuildMeta {
        return BuildMeta(
            buildType = if (BuildInfo.DEBUG) BuildType.DEBUG_SC else BuildType.RELEASE_SC,
            isDebuggable = true,
            applicationName = "SchildiChat Revenge",
            productionApplicationName = "SchildiRevenge",
            applicationId = platformApplicationId,
            lowPrivacyLoggingEnabled = false,
            versionName = platformVersionName,
            versionCode = platformVersionCode,
            gitRevision = BuildInfo.SOURCE_REVISION,
            gitBranchName = "",
            flavorDescription = "",
            flavorShortDescription = ""
        )
    }

    @Provides
    @SingleIn(AppScope::class)
    fun providesCoroutineDispatchers(): CoroutineDispatchers {
        return CoroutineDispatchers.Default
    }

    @Provides
    @SingleIn(AppScope::class)
    fun providesScPreferencesStore(): ScPreferencesStore {
        return RevengePrefs
    }

    @Provides
    @AppCoroutineScope
    @SingleIn(AppScope::class)
    fun providesAppCoroutineScope(): CoroutineScope {
        return ScCoroutines.scope(Dispatchers.Main, "DI")
    }

    @Provides
    @SingleIn(AppScope::class)
    fun providesOkHttpClient(): OkHttpClient {
        return okHttpClient
    }

    @Provides
    @SingleIn(AppScope::class)
    fun providesPlatformContext(): Context {
        return applicationPlatformContext()
    }

    @Provides
    @SingleIn(AppScope::class)
    fun providesOAuthRedirectUrlProvider(): OAuthRedirectUrlProvider {
        return RevengeOAuthRedirectUrlProvider
    }

    @SingleIn(AppScope::class)
    @Provides
    fun provideHttpSettings(
        userAgentProvider: UserAgentProvider,
        proxyProvider: ProxyProvider,
    ): HttpSettings = HttpSettings(
        disableSslVerification = false,
        // Workaround for non-nullable proxy parameter in the SDK, since each call to the ClientBuilder returns a new reference we need to keep
        proxy = proxyProvider.provides(),
        userAgent = userAgentProvider.provide(),
        additionalRootCertificates = null,
        disableBuiltInRootCertificates = false,
    )

    @SingleIn(AppScope::class)
    @Provides
    fun provideRequestConfig(): RequestConfig = RequestConfig(
        timeout = 30_000uL,
        // retryLimit must be non-zero for the SDK to retry API calls in case of error (including 429 Too Many Requests error).
        retryLimit = 3u,
        // Use default values for the rest
        maxConcurrentRequests = null,
        maxRetryTime = null,
    )
}

expect val RevengeOAuthRedirectUrlProvider: OAuthRedirectUrlProvider
