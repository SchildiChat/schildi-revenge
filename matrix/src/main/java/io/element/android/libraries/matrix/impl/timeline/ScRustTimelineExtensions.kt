package io.element.android.libraries.matrix.impl.timeline

import io.element.android.libraries.matrix.api.timeline.item.event.AudioMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.FileMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.ImageLikeMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.ImageMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.MessageTypeWithAttachment
import io.element.android.libraries.matrix.api.timeline.item.event.StickerMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.VideoMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.VoiceMessageType
import io.element.android.libraries.matrix.impl.media.map
import io.element.android.libraries.matrix.impl.media.toRustMediaSource
import org.matrix.rustcomponents.sdk.AudioMessageContent
import org.matrix.rustcomponents.sdk.FileMessageContent
import org.matrix.rustcomponents.sdk.FormattedBody
import org.matrix.rustcomponents.sdk.ImageMessageContent
import org.matrix.rustcomponents.sdk.MessageFormat
import org.matrix.rustcomponents.sdk.MessageType
import org.matrix.rustcomponents.sdk.UnstableVoiceContent
import org.matrix.rustcomponents.sdk.VideoMessageContent
import org.matrix.rustcomponents.sdk.messageEventContentNew
import org.matrix.rustcomponents.sdk.use

private fun MessageTypeWithAttachment.thumbnailSource() = when (this) {
    is FileMessageType -> info?.thumbnailSource
    is ImageLikeMessageType -> info?.thumbnailSource
    is VideoMessageType -> info?.thumbnailSource
    is AudioMessageType, is VoiceMessageType -> null
}

internal fun MessageTypeWithAttachment.remoteAttachmentContent() = source.toRustMediaSource().use { media ->
    val formatted = formattedCaption?.let { FormattedBody(body = it.body, format = MessageFormat.Html) }
    thumbnailSource()?.toRustMediaSource().use { thumb ->
        val type = when (this) {
            is AudioMessageType -> MessageType.Audio(
                content = AudioMessageContent(
                    filename = filename,
                    caption = caption,
                    formattedCaption = formatted,
                    source = media,
                    info = info?.map(),
                    audio = null,
                    voice = null,
                )
            )
            is FileMessageType -> MessageType.File(
                content = FileMessageContent(
                    filename = filename,
                    caption = caption,
                    formattedCaption = formatted,
                    source = media,
                    info = info?.map()?.copy(thumbnailSource = thumb),
                )
            )
            is StickerMessageType, // Stickers are not m.message so if you pass it into here it becomes image
            is ImageMessageType -> MessageType.Image(
                content = ImageMessageContent(
                    filename = filename,
                    caption = caption,
                    formattedCaption = formatted,
                    source = media,
                    info = info?.map()?.copy(thumbnailSource = thumb),
                )
            )
            is VideoMessageType -> MessageType.Video(
                content = VideoMessageContent(
                    filename = filename,
                    caption = caption,
                    formattedCaption = formatted,
                    source = media,
                    info = info?.map()?.copy(thumbnailSource = thumb),
                )
            )
            is VoiceMessageType -> MessageType.Audio(
                content = AudioMessageContent(
                    filename = filename,
                    caption = caption,
                    formattedCaption = formatted,
                    source = media,
                    info = info?.map(),
                    audio = details?.map(),
                    voice = UnstableVoiceContent(),
                )
            )
        }
        messageEventContentNew(type)
    }
}
