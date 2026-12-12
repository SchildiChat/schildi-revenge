package chat.schildi.revenge.model

import chat.schildi.revenge.util.MediaInfoUtil
import chat.schildi.revenge.util.MimeUtil
import io.element.android.libraries.matrix.api.media.AudioInfo
import io.element.android.libraries.matrix.api.media.FileInfo
import io.element.android.libraries.matrix.api.media.ImageInfo
import io.element.android.libraries.matrix.api.media.ThumbnailInfo
import io.element.android.libraries.matrix.api.media.VideoInfo
import io.element.android.libraries.matrix.api.timeline.item.event.AudioMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.FileMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.GalleryMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.ImageMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.LocationMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.MessageType
import io.element.android.libraries.matrix.api.timeline.item.event.MessageTypeWithAttachment
import io.element.android.libraries.matrix.api.timeline.item.event.OtherMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.StickerMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.TextLikeMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.VideoMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.VoiceMessageType
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File
import kotlin.time.Duration.Companion.milliseconds

/**
 * Build a composer [Attachment] for a local file, probing it for mime type,
 * dimensions, duration and thumbnails. Returns null if the file does not exist.
 */
suspend fun buildAttachmentForFile(
    file: File,
    mimeType: String? = null,
    isFileAppOwned: Boolean = false,
): Attachment? = withContext(Dispatchers.IO) {
    if (!file.exists()) {
        return@withContext null
    }
    val resolvedMimeType = mimeType
        ?.substringBefore(';')
        ?.trim()
        ?.lowercase()
        ?.takeUnless { it.isEmpty() || it == "application/octet-stream" }
        ?: MimeUtil.detectMimeType(file)
    val attachmentType = MimeUtil.classifyFromMime(resolvedMimeType)
    val fileSize = file.length()
    when (attachmentType) {
        MimeUtil.AttachmentKind.IMAGE -> {
            val measures = MediaInfoUtil.probeImage(file)
            val blurhash = MediaInfoUtil.generateImageBlurHash(file)
            Attachment.Image(
                source = DraftAttachmentSource.Local(
                    file.absolutePath,
                    isFileAppOwned = isFileAppOwned,
                ),
                thumbnail = null, // TODO?
                imageInfo = ImageInfo(
                    height = measures.height?.toLong(),
                    width = measures.width?.toLong(),
                    mimetype = resolvedMimeType,
                    size = fileSize,
                    thumbnailInfo = null,
                    thumbnailSource = null,
                    blurhash = blurhash,
                ),
            )
        }
        MimeUtil.AttachmentKind.VIDEO -> {
            val thumbnail = MediaInfoUtil.generateVideoThumbnail(file)
            val blurhash = thumbnail?.let { MediaInfoUtil.generateImageBlurHash(it.thumbnail.data) }
            val thumbnailSize = thumbnail?.thumbnail?.data?.size?.toLong()
            Attachment.Video(
                source = DraftAttachmentSource.Local(
                    file.absolutePath,
                    isFileAppOwned = isFileAppOwned,
                ),
                thumbnail = thumbnail?.thumbnail,
                videoInfo = VideoInfo(
                    duration = thumbnail?.videoMeasures?.durationMs?.milliseconds,
                    height = thumbnail?.videoMeasures?.height?.toLong(),
                    width = thumbnail?.videoMeasures?.width?.toLong(),
                    mimetype = resolvedMimeType,
                    size = fileSize,
                    thumbnailInfo = thumbnail?.thumbnailMeasures?.let {
                        ThumbnailInfo(
                            height = it.height?.toLong(),
                            width = it.width?.toLong(),
                            mimetype = "image/jpeg",
                            size = thumbnailSize,
                        )
                    },
                    thumbnailSource = null,
                    blurhash = blurhash,
                ),
            )
        }
        MimeUtil.AttachmentKind.AUDIO -> {
            val measures = MediaInfoUtil.probeAudio(file)
            Attachment.Audio(
                source = DraftAttachmentSource.Local(
                    file.absolutePath,
                    isFileAppOwned = isFileAppOwned,
                ),
                AudioInfo(
                    duration = measures.durationMs?.milliseconds,
                    size = fileSize,
                    mimetype = resolvedMimeType,
                ),
            )
        }
        MimeUtil.AttachmentKind.OTHER -> {
            Attachment.Generic(
                source = DraftAttachmentSource.Local(
                    file.absolutePath,
                    isFileAppOwned = isFileAppOwned,
                ),
                FileInfo(
                    mimetype = resolvedMimeType,
                    size = fileSize,
                    thumbnailInfo = null,
                    thumbnailSource = null,
                ),
            )
        }
    }
}

/**
 * Whether a message type can be forwarded, i.e. the app has full support for representing, composing
 * and sending these messages ourselves.
 */
fun MessageType.isForwardable() = when (this) {
    // Following are fully supported
    is AudioMessageType,
    is FileMessageType,
    is ImageMessageType,
    is VideoMessageType,
    is TextLikeMessageType -> true
    // Stickers are *special* (not the same as other m.message types), for now we can send them but not forward yet.
    is StickerMessageType -> false
    // Following are not supported yet
    is VoiceMessageType,
    is GalleryMessageType,
    is LocationMessageType,
    is OtherMessageType -> false
}

/**
 * Build a composer [Attachment] backed by the message type's existing remote media source,
 * so it can be sent to another room without re-uploading. Returns null for types the draft
 * model cannot represent.
 */
fun buildRemoteAttachmentForMessage(type: MessageTypeWithAttachment): Attachment? {
    val source = DraftAttachmentSource.Remote(
        mediaSource = type.source,
        filename = type.filename.takeIf { it.isNotBlank() },
    )
    return when (type) {
        is ImageMessageType -> Attachment.Image(
            source = source,
            thumbnail = null,
            imageInfo = type.info ?: ImageInfo(null, null, null, null, null, null, null),
        )
        is VideoMessageType -> Attachment.Video(
            source = source,
            thumbnail = null,
            videoInfo = type.info ?: VideoInfo(null, null, null, null, null, null, null, null),
        )
        is AudioMessageType -> Attachment.Audio(
            source = source,
            audioInfo = type.info ?: AudioInfo(null, null, null),
        )
        is FileMessageType -> Attachment.Generic(
            source = source,
            fileInfo = type.info ?: FileInfo(null, null, null, null),
        )
        is VoiceMessageType, is StickerMessageType -> null
    }
}
