package chat.schildi.matrixsdk.urlpreview

import chat.schildi.revenge.config.ScAppDirs
import dev.zacsweers.metro.Inject
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.timeline.item.event.BundledUrlPreview
import io.element.android.libraries.matrix.api.timeline.item.event.BundledUrlPreviewImage
import kotlinx.coroutines.CancellationException
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.decodeFromStream
import timber.log.Timber
import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

sealed interface UrlPreviewLookup

data class UrlPreviewInfo(
    val url: String,
    val preview: UrlPreview,
)

@Serializable
data class UrlPreview(
    @SerialName("og:image")
    val imageUrl: String? = null,
    @SerialName("og:title")
    val title: String? = null,
    @SerialName("og:description")
    val description: String? = null,
    @SerialName("og:site_name")
    val siteName: String? = null,
    @SerialName("og:image:width")
    val imageWidth: Int? = null,
    @SerialName("og:image:height")
    val imageHeight: Int? = null,
    @SerialName("og:image:type")
    val imageType: String? = null,
) : UrlPreviewLookup

fun UrlPreviewInfo.toBundledUrlPreview() = BundledUrlPreview(
    matchedUrl = url,
    url = url,
    title = preview.title,
    description = preview.description,
    siteName = preview.siteName,
    image = preview.imageUrl?.let { imageUrl ->
        BundledUrlPreviewImage(
            source = MediaSource(imageUrl),
            size = null,
            width = preview.imageWidth?.toLong(),
            height = preview.imageHeight?.toLong(),
            mimetype = preview.imageType,
        )
    }
)

@Serializable
private data class UrlPreviewFileCache(
    val url: String,
    val ts: Long,
    val data: String,
)

const val DEBUG_URL_PREVIEWS = false
private const val PREVIEW_REFRESH_AGE_MILLIS = 6L * 60 * 60 * 1_000

@Inject
class UrlPreviewProvider(
    private val client: MatrixClient
) {
    private val coder = Json { ignoreUnknownKeys = true }
    private val logger = Timber.tag("UrlPreview")
    private val fileCacheLock = ReentrantLock()

    private val cacheDir = File(ScAppDirs.getUserCacheDir(), "url_previews")

    private fun getPreviewCacheFile(url: String): File = File(
        cacheDir,
        MessageDigest.getInstance("SHA-256").digest(url.toByteArray()).joinToString(separator = "") { "%02x".format(it) }
    )

    @OptIn(ExperimentalSerializationApi::class)
    private fun fetchPreviewFromFileCache(file: File): UrlPreviewFileCache? = fileCacheLock.withLock {
        if (file.exists()) {
            var stream: InputStream? = null
            return try {
                stream = file.inputStream()
                coder.decodeFromStream<UrlPreviewFileCache>(stream)
            } catch (t: Throwable) {
                logger.e(t, "Failed to read persisted url preview from file cache")
                null
            } finally {
                try {
                    stream?.close()
                } catch (t: Throwable) {
                    logger.w(t, "Failed to close stream")
                }
            }
        }
        return null
    }

    private fun persistPreviewToFileCache(file: File, url: String, previewData: String): Unit = fileCacheLock.withLock {
        try {
            file.parentFile?.mkdirs() ?: kotlin.run {
                logger.e("Failed to create url preview directory")
                return
            }
            val cacheEntry = UrlPreviewFileCache(
                url = url,
                ts = System.currentTimeMillis(),
                data = previewData
            )
            val data = coder.encodeToString(cacheEntry)
            file.writeText(data, Charsets.UTF_8)
        } catch (t: Throwable) {
            logger.e(t, "Failed to persist url preview")
        }
    }

    suspend fun fetchPreview(
        url: String,
        refreshExisting: Boolean = false,
        onServerLookupTriggered: () -> Unit,
        onServerLookupCancelled: () -> Unit,
        publishPreview: (UrlPreview?) -> Unit,
    ) {
        val cacheFile = getPreviewCacheFile(url)
        val previewFromCache = fetchPreviewFromFileCache(cacheFile)
        if (previewFromCache != null) {
            val preview = previewFromCache.data.decodeUrlPreview()
            publishPreview(preview)
            if (previewFromCache.url == url) {
                if (DEBUG_URL_PREVIEWS) logger.d("Cache hit for ts=${previewFromCache.ts}")
                if (!refreshExisting || previewFromCache.ts + PREVIEW_REFRESH_AGE_MILLIS > System.currentTimeMillis()) {
                    return
                }
            } else {
                if (DEBUG_URL_PREVIEWS) logger.d("Preliminary cache hit for ts=${previewFromCache.ts}, url match=${previewFromCache.url == url}")
            }
        }
        onServerLookupTriggered()
        val previewData = try {
            client.getUrlPreviewJson(url)
        } catch (e: CancellationException) {
            // Happens when scope is cancelled, e.g. composable moved out of screen
            logger.i("Cancelled fetching url preview")
            onServerLookupCancelled()
            return
        } catch (t: Throwable) {
            // Don't print the error message, it can leak the url
            logger.w("Failed to fetch url preview: ${t.javaClass.canonicalName}")
            return
        }
        val preview = previewData.decodeUrlPreview()
        if (DEBUG_URL_PREVIEWS) logger.d("Fetched new url preview, decoded: ${preview != null}")
        publishPreview(preview)
        persistPreviewToFileCache(cacheFile, url, previewData)
    }

    private fun String.decodeUrlPreview(): UrlPreview? {
        return try {
            coder.decodeFromString<UrlPreview>(this)
        } catch (t: Throwable) {
            Timber.tag("UrlPreviewProvider").e(t, "Failed to decode url preview")
            null
        }
    }
}
