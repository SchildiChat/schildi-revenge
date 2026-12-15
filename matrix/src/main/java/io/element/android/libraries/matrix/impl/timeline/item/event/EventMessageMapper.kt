/*
 * Copyright (c) 2025 Element Creations Ltd.
 * Copyright 2023-2025 New Vector Ltd.
 *
 * SPDX-License-Identifier: AGPL-3.0-only OR LicenseRef-Element-Commercial.
 * Please see LICENSE files in the repository root for full details.
 */

package io.element.android.libraries.matrix.impl.timeline.item.event

import io.element.android.libraries.matrix.api.timeline.item.EventThreadInfo
import io.element.android.libraries.matrix.api.timeline.item.event.AudioMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.EmoteMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.FileMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.FormattedBody
import io.element.android.libraries.matrix.api.timeline.item.event.GalleryItemType
import io.element.android.libraries.matrix.api.timeline.item.event.GalleryMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.ImageMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.InReplyTo
import io.element.android.libraries.matrix.api.timeline.item.event.LocationMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.MessageContent
import io.element.android.libraries.matrix.api.timeline.item.event.MessageFormat
import io.element.android.libraries.matrix.api.timeline.item.event.NoticeMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.OtherMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.TextMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.VideoMessageType
import io.element.android.libraries.matrix.api.timeline.item.event.VoiceMessageType
import io.element.android.libraries.matrix.impl.media.map
import io.element.android.libraries.matrix.impl.room.location.into
import io.element.android.libraries.matrix.impl.timeline.reply.InReplyToMapper
import org.matrix.rustcomponents.sdk.InReplyToDetails
import org.matrix.rustcomponents.sdk.MessageType
import org.matrix.rustcomponents.sdk.MsgLikeKind
import org.matrix.rustcomponents.sdk.use
import org.matrix.rustcomponents.sdk.FormattedBody as RustFormattedBody
import org.matrix.rustcomponents.sdk.GalleryItemType as RustGalleryItemType
import org.matrix.rustcomponents.sdk.MessageFormat as RustMessageFormat
import org.matrix.rustcomponents.sdk.MessageType as RustMessageType

class EventMessageMapper {
    private val inReplyToMapper by lazy { InReplyToMapper(TimelineEventContentMapper()) }

    fun map(message: MsgLikeKind.Message, inReplyTo: InReplyToDetails?, threadInfo: EventThreadInfo?): MessageContent = message.use {
        val type = it.content.msgType.use(this::mapMessageType)
        val inReplyToEvent: InReplyTo? = inReplyTo?.use(inReplyToMapper::map)
        MessageContent(
            body = it.content.body,
            inReplyTo = inReplyToEvent,
            isEdited = it.content.isEdited,
            threadInfo = threadInfo,
            type = type,
            isRoomMention = it.content.mentions?.room,
            perMessageProfile = it.content.perMessageProfile?.map(), // SC
        )
    }

    fun mapMessageType(type: RustMessageType) = when (type) {
        is RustMessageType.Audio -> {
            when (type.content.voice) {
                null -> {
                    AudioMessageType(
                        filename = type.content.filename,
                        caption = type.content.caption,
                        formattedCaption = type.content.formattedCaption?.map(),
                        source = type.content.source.map(),
                        info = type.content.info?.map(),
                        urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
                    )
                }
                else -> {
                    VoiceMessageType(
                        filename = type.content.filename,
                        caption = type.content.caption,
                        formattedCaption = type.content.formattedCaption?.map(),
                        source = type.content.source.map(),
                        info = type.content.info?.map(),
                        details = type.content.audio?.map(),
                        urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
                    )
                }
            }
        }
        is RustMessageType.File -> {
            FileMessageType(
                filename = type.content.filename,
                caption = type.content.caption,
                formattedCaption = type.content.formattedCaption?.map(),
                source = type.content.source.map(),
                info = type.content.info?.map(),
                urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
            )
        }
        is RustMessageType.Image -> {
            ImageMessageType(
                filename = type.content.filename,
                caption = type.content.caption,
                formattedCaption = type.content.formattedCaption?.map(),
                source = type.content.source.map(),
                info = type.content.info?.map(),
                urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
            )
        }
        is RustMessageType.Notice -> {
            NoticeMessageType(
                type.content.body,
                type.content.formatted?.map(),
                urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
            )
        }
        is RustMessageType.Text -> {
            TextMessageType(
                type.content.body,
                type.content.formatted?.map(),
                urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
            )
        }
        is RustMessageType.Emote -> {
            EmoteMessageType(
                type.content.body,
                type.content.formatted?.map(),
                urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
            )
        }
        is RustMessageType.Video -> {
            VideoMessageType(
                filename = type.content.filename,
                caption = type.content.caption,
                formattedCaption = type.content.formattedCaption?.map(),
                source = type.content.source.map(),
                info = type.content.info?.map(),
                urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
            )
        }
        is RustMessageType.Location -> {
            LocationMessageType(
                body = type.content.body,
                geoUri = type.content.geoUri,
                description = type.content.description,
                assetType = type.content.asset.into()
            )
        }
        is MessageType.Other -> {
            OtherMessageType(type.msgtype, type.body)
        }
        is MessageType.Gallery -> {
            GalleryMessageType(
                body = type.content.body,
                formatted = type.content.formatted?.map(),
                items = type.content.itemtypes.map { mapGalleryItemType(it) },
            )
        }
    }

    private fun mapGalleryItemType(type: RustGalleryItemType): GalleryItemType = when (type) {
        is RustGalleryItemType.Image -> {
            GalleryItemType.Image(
                content = ImageMessageType(
                    filename = type.content.filename,
                    caption = type.content.caption,
                    formattedCaption = type.content.formattedCaption?.map(),
                    source = type.content.source.map(),
                    info = type.content.info?.map(),
                    urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
                )
            )
        }
        is RustGalleryItemType.Audio -> {
            GalleryItemType.Audio(
                content = AudioMessageType(
                    filename = type.content.filename,
                    caption = type.content.caption,
                    formattedCaption = type.content.formattedCaption?.map(),
                    source = type.content.source.map(),
                    info = type.content.info?.map(),
                    urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
                )
            )
        }
        is RustGalleryItemType.Video -> {
            GalleryItemType.Video(
                content = VideoMessageType(
                    filename = type.content.filename,
                    caption = type.content.caption,
                    formattedCaption = type.content.formattedCaption?.map(),
                    source = type.content.source.map(),
                    info = type.content.info?.map(),
                    urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
                )
            )
        }
        is RustGalleryItemType.File -> {
            GalleryItemType.File(
                content = FileMessageType(
                    filename = type.content.filename,
                    caption = type.content.caption,
                    formattedCaption = type.content.formattedCaption?.map(),
                    source = type.content.source.map(),
                    info = type.content.info?.map(),
                    urlPreviews = type.content.urlPreviews?.map { it.map() }, // SC
                )
            )
        }
        is RustGalleryItemType.Other -> {
            GalleryItemType.Other(
                itemType = type.itemtype,
                body = type.body,
            )
        }
    }

    // SC
    fun mapInReplyTo(inReplyTo: InReplyToDetails?) = inReplyTo?.use(inReplyToMapper::map)
}

private fun RustFormattedBody.map(): FormattedBody = FormattedBody(
    format = format.map(),
    body = body
)

private fun RustMessageFormat.map(): MessageFormat {
    return when (this) {
        RustMessageFormat.Html -> MessageFormat.HTML
        is RustMessageFormat.Unknown -> MessageFormat.UNKNOWN
    }
}
