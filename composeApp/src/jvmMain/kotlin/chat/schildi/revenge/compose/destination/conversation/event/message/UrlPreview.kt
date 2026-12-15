package chat.schildi.revenge.compose.destination.conversation.event.message

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.max
import chat.schildi.matrixsdk.urlpreview.UrlPreviewInfo
import chat.schildi.matrixsdk.urlpreview.UrlPreviewStateProvider
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.matrixsdk.urlpreview.UrlPreviewStateHolder
import chat.schildi.matrixsdk.urlpreview.toBundledUrlPreview
import chat.schildi.revenge.preferences.value
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.compose.components.thenIf
import chat.schildi.revenge.compose.media.rememberAnimatedImageTransform
import chat.schildi.revenge.compose.media.imageLoader
import chat.schildi.revenge.model.LocalMediaPolicy
import chat.schildi.revenge.model.conversation.firstPreviewUrl
import chat.schildi.theme.LocalMessageStyle
import coil3.compose.AsyncImagePainter
import coil3.compose.SubcomposeAsyncImage
import coil3.compose.SubcomposeAsyncImageContent
import com.beeper.android.messageformat.MatrixBodyParseResult
import io.element.android.libraries.matrix.api.timeline.item.event.BundledUrlPreview
import io.element.android.libraries.matrixmedia.api.MediaRequestData
import kotlin.math.max

private val blockedPreviewTitles = setOf(
    "Sign in - Google Accounts",
)

/**
 * Provides a [UrlPreviewStateProvider] to the composition.
 */
val LocalUrlPreviewStateProvider = staticCompositionLocalOf<UrlPreviewStateProvider?> { null }

@Composable
fun resolveUrlPreview(body: MatrixBodyParseResult, bundledPreviews: List<BundledUrlPreview>?): BundledUrlPreview? {
    if (LocalMessageRenderContext.current != MessageRenderContext.NORMAL) {
        return null
    }
    // Prefer bundled url previews from the message if available
    val previewableUrls = if (bundledPreviews != null) {
        // Explicit url-preview opt-out
        if (bundledPreviews.isEmpty()) {
            return null
        }
        // Explicit url preview
        bundledPreviews.firstOrNull { it != BundledUrlPreview(matchedUrl = it.matchedUrl) }?.let {
            return it
        }
        // No preview data but matched url exist -> use as url preview allow list
        bundledPreviews.mapNotNull { it.matchedUrl }.also {
            if (it.isEmpty()) {
                return null
            }
        }
    } else {
        null
    }

    // This will be null when url previews are disabled for this room
    val urlPreviewStateProvider = LocalUrlPreviewStateProvider.current ?: return null
    // Whether to only preview links that explicitly contain "https://" at the beginning.
    val requireExplicitHttps = ScPrefs.URL_PREVIEWS_REQUIRE_EXPLICIT_LINKS.value()
    val previewUrl = body.firstPreviewUrl(requireExplicitHttps, previewableUrls) ?: return null
    val previewStateHolder = remember(previewUrl, urlPreviewStateProvider) {
        urlPreviewStateProvider.getStateHolder(previewUrl)
    }
    val preview = previewStateHolder.state.collectAsState().value ?: return null
    if (preview.title?.trim() in blockedPreviewTitles) return null
    return UrlPreviewInfo(previewStateHolder.url, preview).toBundledUrlPreview()
}

@Composable
fun UrlPreviewView(
    urlPreview: BundledUrlPreview,
    urlPreviewStateHolder: UrlPreviewStateHolder?,
    paddingValues: PaddingValues = PaddingValues(bottom = Dimens.Conversation.replyItemPadding),
    modifier: Modifier = Modifier,
    onLongCLick: (() -> Unit)? = null,
    onClick: () -> Unit,
) {
    if (LocalMessageRenderContext.current != MessageRenderContext.NORMAL) {
        return
    }
    Column(
        modifier
            // Similar background design to InReplyToView
            .padding(paddingValues)
            .clip(Dimens.Conversation.UrlPreview.cardShape)
            .background(MaterialTheme.colorScheme.surface)
            .border(Dimens.Conversation.UrlPreview.cardBorderWidth, MaterialTheme.colorScheme.tertiary, Dimens.Conversation.UrlPreview.cardShape) // Add border so link previews look different from replies
            .combinedClickable(onClick = onClick, onLongClick = onLongCLick)
            .padding(Dimens.Conversation.UrlPreview.cardInnerPadding)
    ) {
        val titleColumnHeight = remember { mutableIntStateOf(0) }
        val density = LocalDensity.current
        val textStyle = LocalMessageStyle.current.textStyle
        val image = urlPreview.image?.takeIf { LocalMediaPolicy.current.allowLinkPreviewThumbnail() }
        Row {
            if (image != null) {
                // Reserve the thumbnail area at its size from the start (aspect ratio when known),
                // and re-fit it to the actual image once it has loaded, so the final result
                // always matches the image (reported measures can be wrong).
                val reservedSize = fitImageSize(
                    image.width,
                    image.height,
                    titleColumnHeight.intValue,
                    density,
                )
                val fixedBoxModifier = Modifier.sizeIn(
                    maxWidth = Dimens.Conversation.UrlPreview.imageMaxWidth,
                    maxHeight = max(Dimens.Conversation.UrlPreview.imageMinHeight, density.run { titleColumnHeight.intValue.toDp() }),
                    minWidth = Dimens.Conversation.UrlPreview.imageMinSize,
                    minHeight = Dimens.Conversation.UrlPreview.imageMinSize,
                )
                SubcomposeAsyncImage(
                    modifier = Modifier.align(Alignment.Top),
                    imageLoader = imageLoader(),
                    model = MediaRequestData(image.source, MediaRequestData.Kind.Content),
                    transform = rememberAnimatedImageTransform(),
                    contentScale = ContentScale.Fit,
                    alignment = Alignment.Center,
                    contentDescription = null,
                ) {
                    val state = painter.state.collectAsState().value
                    if (urlPreviewStateHolder != null) {
                        LaunchedEffect(state, image.source, urlPreview.url) {
                            if (state is AsyncImagePainter.State.Error) {
                                urlPreviewStateHolder.onImageError(image.source.safeUrl)
                            }
                        }
                    }
                    // Once the image has loaded, its actual measures win over the reserved size.
                    val loadedSize = if (state is AsyncImagePainter.State.Success) {
                        fitImageSize(
                            painter.intrinsicSize.width.toLong(),
                            painter.intrinsicSize.height.toLong(),
                            titleColumnHeight.intValue,
                            density,
                        )
                    } else {
                        null
                    }
                    val thumbnailSize = loadedSize ?: reservedSize
                    val thumbnailModifier = if (thumbnailSize != null) {
                        with(density) {
                            Modifier.size(thumbnailSize.width.toDp(), thumbnailSize.height.toDp())
                        }
                    } else {
                        fixedBoxModifier
                    }
                    val innerModifier = thumbnailModifier
                        .fillMaxSize()
                        .padding(Dimens.Conversation.UrlPreview.imagePadding)
                        .clip(Dimens.Conversation.UrlPreview.imageShape)
                    when (state) {
                        is AsyncImagePainter.State.Success -> SubcomposeAsyncImageContent(
                            modifier = innerModifier,
                        )
                        else -> Box(
                            modifier = innerModifier
                                .background(MaterialTheme.colorScheme.surfaceVariant),
                        )
                    }
                }
            }
            Column(
                Modifier
                    .padding(horizontal = Dimens.Conversation.UrlPreview.titlePaddingHorizontal)
                    .align(Alignment.CenterVertically)
                    .onGloballyPositioned { titleColumnHeight.intValue = it.size.height },
            ) {
                urlPreview.title?.let { title ->
                    Text(
                        text = title.trim(),
                        style = textStyle,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 4,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                urlPreview.siteName?.let { site ->
                    Text(
                        text = site.trim(),
                        style = textStyle,
                        color = MaterialTheme.colorScheme.secondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        urlPreview.description?.let { description ->
            val sanitized = description.replace("\n\n", "\n").replace("\n", " ").trim()
            var expanded by remember { mutableStateOf(false) }
            Text(
                text = sanitized,
                style = textStyle,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = if (expanded) 50 else 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .thenIf(image != null || urlPreview.title != null || urlPreview.siteName != null) { padding(top = Dimens.Conversation.UrlPreview.descriptionTopPadding) }
                    .clip(Dimens.Conversation.UrlPreview.descriptionShape)
                    .combinedClickable(onLongClick = onLongCLick) { expanded = !expanded }
                    .padding(horizontal = Dimens.Conversation.UrlPreview.descriptionPaddingHorizontal),
            )
        }
    }
}

private fun fitImageSize(
    imageWidth: Long?,
    imageHeight: Long?,
    titleColumnHeightPx: Int,
    density: Density,
): Size? {
    val widthPx = imageWidth?.takeIf { it > 0 } ?: return null
    val heightPx = imageHeight?.takeIf { it > 0 } ?: return null
    val aspect = widthPx.toFloat() / heightPx
    val maxWidthPx = with(density) { Dimens.Conversation.UrlPreview.imageMaxWidth.toPx() }
    val maxHeightPx = with(density) { max(Dimens.Conversation.UrlPreview.imageMinHeight.toPx(), titleColumnHeightPx.toFloat()) }
    val minWidthPx = with(density) { Dimens.Conversation.UrlPreview.imageMinSize.toPx() }
    var width = maxWidthPx
    var height = width / aspect
    if (height > maxHeightPx) {
        height = maxHeightPx
        width = height * aspect
    }
    return Size(maxOf(width, minWidthPx), maxOf(height, minWidthPx))
}
