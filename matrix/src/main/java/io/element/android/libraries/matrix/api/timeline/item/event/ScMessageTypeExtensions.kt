package io.element.android.libraries.matrix.api.timeline.item.event

import io.element.android.libraries.matrix.api.media.MediaSource

data class BundledUrlPreview(
    val matchedUrl: String?,
    val url: String?,
    val title: String?,
    val description: String?,
    val siteName: String?,
    val image: BundledUrlPreviewImage?,
)

data class BundledUrlPreviewImage(
    val source: MediaSource,
    val size: Long?,
    val width: Long?,
    val height: Long?,
    val mimetype: String?,
)
