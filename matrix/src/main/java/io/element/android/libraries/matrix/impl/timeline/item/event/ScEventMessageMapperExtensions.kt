package io.element.android.libraries.matrix.impl.timeline.item.event

import io.element.android.libraries.matrix.api.timeline.item.event.BundledUrlPreview
import io.element.android.libraries.matrix.api.timeline.item.event.BundledUrlPreviewImage
import io.element.android.libraries.matrix.impl.media.map
import org.matrix.rustcomponents.sdk.UrlPreview
import org.matrix.rustcomponents.sdk.UrlPreviewImage

internal fun UrlPreview.map(): BundledUrlPreview = BundledUrlPreview(
    matchedUrl = matchedUrl,
    url = url,
    title = title,
    description = description,
    siteName = siteName,
    image = image?.map(),
)

private fun UrlPreviewImage.map(): BundledUrlPreviewImage = BundledUrlPreviewImage(
    source = source.map(),
    size = size?.toLong(),
    width = width?.toLong(),
    height = height?.toLong(),
    mimetype = mimetype,
)
