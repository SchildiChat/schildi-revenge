package io.element.android.libraries.matrix.api.timeline.item.event

import io.element.android.libraries.matrix.api.media.MediaSource

data class BundledUrlPreview(
    val matchedUrl: String?,
    val url: String? = null,
    val title: String? = null,
    val description: String? = null,
    val siteName: String? = null,
    val image: BundledUrlPreviewImage? = null,
) {
    fun hasPreview() = title != null || description != null || siteName != null || image != null
}

data class BundledUrlPreviewImage(
    val source: MediaSource,
    val size: Long? = null,
    val width: Long? = null,
    val height: Long? = null,
    val mimetype: String? = null,
)
