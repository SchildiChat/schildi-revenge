package chat.schildi.revenge.compose.composer

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.dp
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.compose.components.thenIf
import chat.schildi.revenge.compose.destination.conversation.event.message.FileMessageContent
import chat.schildi.revenge.compose.destination.conversation.event.message.FileMessageRenderType
import chat.schildi.revenge.compose.destination.conversation.event.message.ImageMessageContent
import chat.schildi.revenge.compose.destination.conversation.event.message.VideoMessageContent
import chat.schildi.revenge.compose.destination.conversation.event.message.VideoThumbnailRequestKind
import chat.schildi.revenge.model.Attachment
import chat.schildi.revenge.model.DraftAttachmentSource
import io.element.android.libraries.matrixmedia.api.MediaRequestData
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_clear_attachment

@Composable
fun ComposerAttachment(
    attachment: Attachment?,
    isLoading: Boolean,
    onRemoveClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    if (attachment == null && !isLoading) return
    Row(
        modifier.composerAttachmentBackground(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier.weight(1f, fill = false),
            contentAlignment = Alignment.Center,
        ) {
            if (attachment != null) {
                ComposerAttachmentContent(
                    attachment,
                    modifier = Modifier.thenIf(isLoading) {
                        alpha(0.5f)
                    }
                )
            }
            if (isLoading) {
                CircularProgressIndicator(Modifier.padding(Dimens.windowPadding))
            }
        }
        if (attachment != null) {
            IconButton(onClick = onRemoveClick) {
                Icon(
                    Icons.Default.Clear,
                    stringResource(Res.string.action_clear_attachment),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

@Composable
fun Modifier.composerAttachmentBackground() = padding(horizontal = Dimens.windowPadding, vertical = 8.dp)
    .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(12.dp))
    .padding(Dimens.Conversation.messageBubbleInnerPadding)

@Composable
fun ComposerAttachmentContent(
    attachment: Attachment,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        when (attachment) {
            is Attachment.Image -> {
                ImageMessageContent(
                    eventId = null,
                    model = when (val source = attachment.source) {
                        is DraftAttachmentSource.Local -> source.file
                        is DraftAttachmentSource.Remote -> MediaRequestData(
                            source.mediaSource,
                            MediaRequestData.Kind.Content,
                        )
                    },
                    minWidth = Dimens.Conversation.imageMinWidth,
                    minHeight = Dimens.Conversation.imageMinHeight,
                    maxWidth = Dimens.Conversation.imageMaxWidth,
                    maxHeight = Dimens.Conversation.imageRepliedToMaxHeight,
                )
            }

            is Attachment.Video -> {
                VideoMessageContent(
                    eventId = null,
                    model = attachment.thumbnail?.data ?: when (val source = attachment.source) {
                        is DraftAttachmentSource.Local -> source.file
                        is DraftAttachmentSource.Remote -> MediaRequestData(
                            attachment.videoInfo.thumbnailSource ?: source.mediaSource,
                            VideoThumbnailRequestKind,
                        )
                    },
                    minWidth = Dimens.Conversation.imageMinWidth,
                    minHeight = Dimens.Conversation.imageMinHeight,
                    maxWidth = Dimens.Conversation.imageMaxWidth,
                    maxHeight = Dimens.Conversation.imageRepliedToMaxHeight,
                )
            }

            is Attachment.Audio -> {
                FileMessageContent(
                    type = FileMessageRenderType.AUDIO,
                    filename = attachment.source.filename,
                    messageMetadata = null,
                    interactionState = null,
                )
            }

            is Attachment.Generic -> {
                FileMessageContent(
                    type = FileMessageRenderType.FILE,
                    filename = attachment.source.filename,
                    messageMetadata = null,
                    interactionState = null,
                )
            }
        }
    }
}
