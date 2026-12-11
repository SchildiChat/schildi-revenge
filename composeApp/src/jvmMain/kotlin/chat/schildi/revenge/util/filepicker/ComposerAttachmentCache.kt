package chat.schildi.revenge.util.filepicker

import chat.schildi.revenge.config.ScAppDirs
import chat.schildi.revenge.util.MimeUtil
import chat.schildi.revenge.util.toSafeFilename
import java.io.File
import kotlin.uuid.Uuid

/**
 * App-owned cache for attachments imported into the composer from external sources
 * (file picker, clipboard). Files created here are tracked as app-owned, so they are
 * cleaned up when the draft attachment changes or after sending.
 */
internal object ComposerAttachmentCache {
    private val baseDir: File
        get() = File(ScAppDirs.getUserCacheDir(), "composerAttachments")

    fun createImportFile(mimeType: String?, displayName: String?): File {
        val importDir = File(baseDir, Uuid.random().toString())
        check(importDir.mkdirs()) { "Failed to create composer attachment cache directory" }
        return File(importDir, buildFilename(mimeType, displayName))
    }

    private fun buildFilename(mimeType: String?, displayName: String?): String {
        val candidate = displayName
            ?.substringAfterLast('/')
            ?.substringAfterLast('\\')
            ?.takeIf(String::isNotEmpty)
            ?.toSafeFilename(fallback = "attachment")
            ?: "attachment"
        val existingExtension = candidate.substringAfterLast('.', missingDelimiterValue = "")
            .takeIf(String::isNotEmpty)
        val inferredExtension = mimeType?.let { MimeUtil.extensionForMime(it) }
        val extension = existingExtension ?: inferredExtension
        val suffix = extension?.let { ".$it" }.orEmpty()
        val stem = if (existingExtension == null) candidate else candidate.dropLast(existingExtension.length + 1)
        return (stem + suffix).toSafeFilename(fallback = "attachment$suffix")
    }
}