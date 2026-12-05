package chat.schildi.revenge.model

import chat.schildi.revenge.util.ScJson
import chat.schildi.revenge.util.tryOrNull
import com.beeper.android.messageformat.markdown.MatrixInlineEntity
import io.element.android.libraries.matrix.api.media.ImageInfo
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.media.ThumbnailInfo
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.longOrNull

fun MatrixInlineEntity.InlineImage.toSdkImageInfo(): ImageInfo {
    val info = packInfo?.let {
        tryOrNull {
            ScJson.parseToJsonElement(it).jsonObject
        }
    }
    val thumbnailInfo = (info?.get("thumbnail_info") as? JsonObject)?.let { thumb ->
        ThumbnailInfo(
            height = (thumb["h"] as? JsonPrimitive)?.longOrNull,
            width = (thumb["w"] as? JsonPrimitive)?.longOrNull,
            mimetype = (thumb["mimetype"] as? JsonPrimitive)?.contentOrNull,
            size = (thumb["size"] as? JsonPrimitive)?.longOrNull,
        )
    }
    val thumbnailSource = info?.let { obj ->
        val thumbnailFile = obj["thumbnail_file"] as? JsonObject
        if (thumbnailFile != null) {
            (thumbnailFile["url"] as? JsonPrimitive)?.contentOrNull?.let { url ->
                MediaSource(url, json = JsonObject(mapOf("file" to thumbnailFile)).toString())
            }
        } else {
            (obj["thumbnail_url"] as? JsonPrimitive)?.contentOrNull?.let { MediaSource(it) }
        }
    }
    return ImageInfo(
        height = image.height?.toLong(),
        width = image.width?.toLong(),
        mimetype = (info?.get("mimetype") as? JsonPrimitive)?.contentOrNull,
        size = (info?.get("size") as? JsonPrimitive)?.longOrNull,
        thumbnailInfo = thumbnailInfo,
        thumbnailSource = thumbnailSource,
        blurhash = (info?.get("xyz.amorgan.blurhash") as? JsonPrimitive)?.contentOrNull,
    )
}