package chat.schildi.revenge

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.ParagraphStyle
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.sp
import chat.schildi.revenge.actions.AppMessage
import chat.schildi.revenge.actions.LocalKeyboardActionHandler
import chat.schildi.revenge.actions.LocalRoomContextSuggestionsProvider
import chat.schildi.revenge.actions.currentActionContext
import chat.schildi.revenge.compose.components.LocalSessionId
import chat.schildi.resources.toStringHolder
import chat.schildi.theme.LocalMessageStyle
import chat.schildi.theme.scExposures
import com.beeper.android.messageformat.DefaultMatrixBodyStyledFormatter
import com.beeper.android.messageformat.DetailsAttributes
import com.beeper.android.messageformat.DrawPosition
import com.beeper.android.messageformat.HeadingAttributes
import com.beeper.android.messageformat.InlineImageInfo
import com.beeper.android.messageformat.ListItemAttributes
import com.beeper.android.messageformat.MENTION_ROOM
import com.beeper.android.messageformat.MatrixBodyDrawStyle
import com.beeper.android.messageformat.MatrixBodyPreFormatStyle
import com.beeper.android.messageformat.MatrixBodyStyledFormatter
import com.beeper.android.messageformat.MatrixHtmlParser
import com.beeper.android.messageformat.MatrixToLink
import com.beeper.android.messageformat.SpanAttributes
import com.beeper.android.messageformat.markdown.MarkdownFeature
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.EventId
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.RoomIdOrAlias
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.room.CreateTimelineParams
import kotlinx.coroutines.launch
import shire.res.generated.resources.Res
import shire.res.generated.resources.failed_to_resolve_room
import kotlin.jvm.optionals.getOrNull

object MessageFormatDefaults {
    val blockIndention = 16.sp
    val parser: MatrixHtmlParser = MatrixHtmlParser()
    const val INLINE_IMAGE_PLACEHOLDER = "\uFFFD"
    val parseStyleForStrippedFormatting = MatrixBodyPreFormatStyle(
        detailsSummaryIndicatorPlaceholder = "",
    )
    val parseStyle: MatrixBodyPreFormatStyle = MatrixBodyPreFormatStyle(
        formatRoomMention = {
            // Wrap in non-breakable space to add padding for background
            "\u00A0$MENTION_ROOM\u00A0"
        },
        formatUserMention = { _, content ->
            // Wrap in non-breakable space to add padding for background
            buildAnnotatedString {
                append("\u00A0")
                append(content)
                append("\u00A0")
            }
        },
        formatInlineImageFallback = {
            // Anything that's not length 1 will cause spans that come after the image to misalign later (JVM bug?)
            it.alt?.takeIf { it.length == 1 }
                ?: it.title?.takeIf { it.length == 1 }
                ?: INLINE_IMAGE_PLACEHOLDER
        },
        stripPerMessageProfileFallback = true,
    )
    val composerParseStyle = MatrixBodyPreFormatStyle()
    val plaintextFormatter = object : MatrixBodyStyledFormatter() {
        override fun formatHeading(attributes: HeadingAttributes, context: FormatContext) = listOf(ParagraphStyle())
        override fun formatSpan(attributes: SpanAttributes, context: FormatContext) = null
        override fun formatInlineCode(context: FormatContext) = null
        override fun formatCodeBlock(context: FormatContext) = null
        override fun formatBlockQuote(depth: Int, context: FormatContext) = listOf(ParagraphStyle())
        override fun formatRoomMention(context: FormatContext) = null
        override fun formatUserMention(mention: MatrixToLink.UserMention, context: FormatContext) = null
        override fun formatRoomLink(roomLink: MatrixToLink.RoomLink, context: FormatContext) = null
        override fun formatMessageLink(messageLink: MatrixToLink.MessageLink, context: FormatContext) = null
        override fun formatWebLink(href: String, context: FormatContext) = null
        override fun formatUnorderedListItem(attributes: ListItemAttributes, context: FormatContext) = listOf(ParagraphStyle())
        override fun formatOrderedListItem(attributes: ListItemAttributes, context: FormatContext) = listOf(ParagraphStyle())
        override fun formatTable(depth: Int, context: FormatContext) = listOf(ParagraphStyle())
        override fun tableIndention(depth: Int) = 0.sp
        override fun formatDetailsSummary(attributes: DetailsAttributes, context: FormatContext) = listOf(ParagraphStyle())
        override fun formatDetailsContent(attributes: DetailsAttributes, context: FormatContext) = listOf(ParagraphStyle())
    }
}

val LocalMatrixBodyFormatter = compositionLocalOf<MatrixBodyStyledFormatter> {
    throw IllegalStateException("Accessed uninitialized LocalMatrixBodyFormatter")
}
val LocalMatrixBodyDrawStyle = compositionLocalOf { MatrixBodyDrawStyle() }

@Composable
fun matrixBodyFormatter(forComposer: Boolean = false): MatrixBodyStyledFormatter {
    val density = LocalDensity.current
    val textMeasurer = rememberTextMeasurer()
    val textStyle = LocalMessageStyle.current.textStyle
    val textColor = MaterialTheme.colorScheme.onSurface
    val syntaxColor = MaterialTheme.colorScheme.onSurfaceVariant
    val accentColor = MaterialTheme.scExposures.accentColor
    val linkColor = MaterialTheme.scExposures.linkColor
    val mentionColor = if (forComposer) {
        MaterialTheme.scExposures.accentColor
    } else {
        MaterialTheme.scExposures.mentionFg
    }
    val mentionHighlightColor = if (forComposer) {
        MaterialTheme.colorScheme.error
    } else {
        MaterialTheme.scExposures.mentionFgHighlight
    }
    val sessionId = LocalSessionId.current
    val roomId = LocalRoomContextSuggestionsProvider.current?.roomId
    val keyHandler = LocalKeyboardActionHandler.current
    val destinationStateHolder = LocalDestinationState.current
    val scope = rememberCoroutineScope()
    val actionContext = currentActionContext()
    return remember(
        density,
        textMeasurer,
        textStyle,
        textColor,
        syntaxColor,
        accentColor,
        linkColor,
        mentionColor,
        mentionHighlightColor,
        sessionId,
        roomId,
        keyHandler,
        destinationStateHolder,
        actionContext,
        forComposer,
    ) {
        val urlStyle = TextLinkStyles(SpanStyle(color = linkColor))
        object : DefaultMatrixBodyStyledFormatter(
            density,
            textMeasurer,
            textStyle,
            urlStyle = urlStyle,
            blockIndention = MessageFormatDefaults.blockIndention,
            handleWebLinkClick = { keyHandler.openLink(it) },
        ) {
            override fun formatUserMention(
                mention: MatrixToLink.UserMention,
                context: FormatContext,
            ) = listOfNotNull(
                if (forComposer) null else LinkAnnotation.Clickable("user_mention_click", TextLinkStyles()) {
                    if (interceptLinkClicks(context)) {
                        return@Clickable
                    }
                    sessionId ?: return@Clickable
                    destinationStateHolder?.navigate(mention.toDestination(sessionId, roomId))
                },
                if (mention.isAutoLink) {
                    SpanStyle(color = linkColor)
                } else if (sessionId?.value == mention.userId) {
                    SpanStyle(
                        color = mentionHighlightColor,
                        fontWeight = if (forComposer) null else FontWeight.Bold,
                    )
                } else {
                    SpanStyle(
                        color = mentionColor,
                        fontWeight = if (forComposer) null else FontWeight.Bold,
                    )
                }
            )
            override fun formatRoomMention(context: FormatContext) = listOf(
                SpanStyle(
                    color = mentionHighlightColor,
                    fontWeight = if (forComposer) null else FontWeight.Bold,
                )
            )

            override fun formatRoomLink(
                roomLink: MatrixToLink.RoomLink,
                context: FormatContext
            ) = listOf(
                LinkAnnotation.Clickable("room_link_click", urlStyle) {
                    if (interceptLinkClicks(context)) {
                        return@Clickable
                    }
                    sessionId ?: return@Clickable
                    scope.launch {
                        val result = roomLink.toDestination(sessionId)
                        val destination = result.getOrNull()
                        if (result.isFailure || destination == null) {
                            actionContext.publishMessage(
                                AppMessage(
                                    result.exceptionOrNull()?.message?.toStringHolder()
                                        ?: Res.string.failed_to_resolve_room.toStringHolder(),
                                    isError = true,
                                )
                            )
                        } else {
                            destinationStateHolder?.navigate(destination, NavigationPreference.NEW_WINDOW_SAME_TASK)
                        }
                    }
                }
            )

            override fun formatMessageLink(
                messageLink: MatrixToLink.MessageLink,
                context: FormatContext
            ) = listOf(
                LinkAnnotation.Clickable("message_link_click", urlStyle) {
                    if (interceptLinkClicks(context)) {
                        return@Clickable
                    }
                    sessionId ?: return@Clickable
                    scope.launch {
                        val result = messageLink.toDestination(sessionId)
                        val destination = result.getOrNull()
                        if (result.isFailure || destination == null) {
                            actionContext.publishMessage(
                                AppMessage(
                                    result.exceptionOrNull()?.message?.toStringHolder()
                                        ?: Res.string.failed_to_resolve_room.toStringHolder(),
                                    isError = true,
                                )
                            )
                        } else {
                            destinationStateHolder?.navigate(destination, NavigationPreference.NEW_WINDOW_SAME_TASK)
                        }
                    }
                }
            )

            override fun formatSyntaxMarker(feature: MarkdownFeature, context: FormatContext) = listOf(
                SpanStyle(color = syntaxColor)
            )

            override fun formatSpan(attributes: SpanAttributes, context: FormatContext) =
                if (forComposer && attributes.isSpoiler) {
                    listOf(SpanStyle(background = textColor.copy(alpha = 0.24f)))
                } else {
                    super.formatSpan(attributes, context)
                }

            override fun formatInlineImageText(image: InlineImageInfo, context: FormatContext) =
                if (forComposer) {
                    listOf(SpanStyle(color = accentColor))
                } else {
                    super.formatInlineImageText(image, context)
                }
        }
    }
}

suspend fun MatrixToLink.RoomLink.toDestination(
    sessionId: SessionId,
    client: MatrixClient? = UiState.currentClientFor(sessionId),
): Result<Destination.Conversation> {
    val roomIdOrAlias: RoomIdOrAlias?
    val safeRoomId = try {
        roomIdOrAlias = RoomIdOrAlias.from(roomId)
        when (roomIdOrAlias) {
            is RoomIdOrAlias.Alias -> client?.resolveRoomAlias(roomIdOrAlias.roomAlias)?.let {
                it.getOrNull()?.getOrNull()?.roomId
                    ?: return Result.failure(it.exceptionOrNull() ?: RuntimeException("Failed to resolve room alias"))
            } ?: return Result.failure(RuntimeException("Failed to resolve room alias"))
            is RoomIdOrAlias.Id -> roomIdOrAlias.roomId
            null -> return Result.failure(IllegalArgumentException("Not a valid room ID"))
        }
    } catch (e: Exception) {
        return Result.failure(e)
    }
    return Result.success(
        Destination.Conversation(
            sessionId = sessionId,
            roomId = safeRoomId,
            alias = (roomIdOrAlias as? RoomIdOrAlias.Alias)?.roomAlias,
            joinServerNames = via,
            allowRoomTypeBasedReNavigation = true,
        )
    )
}

suspend fun MatrixToLink.MessageLink.toDestination(
    sessionId: SessionId,
    client: MatrixClient? = UiState.currentClientFor(sessionId),
): Result<Destination.Conversation> {
    val roomIdOrAlias: RoomIdOrAlias?
    val safeRoomId = try {
        roomIdOrAlias = RoomIdOrAlias.from(roomId)
        when (roomIdOrAlias) {
            is RoomIdOrAlias.Alias -> client?.resolveRoomAlias(roomIdOrAlias.roomAlias)?.let {
                it.getOrNull()?.getOrNull()?.roomId
                    ?: return Result.failure(it.exceptionOrNull() ?: RuntimeException("Failed to resolve room alias"))
            } ?: return Result.failure(RuntimeException("Failed to resolve room alias"))
            is RoomIdOrAlias.Id -> roomIdOrAlias.roomId
            null -> return Result.failure(IllegalArgumentException("Not a valid room ID"))
        }
    } catch (e: Exception) {
        return Result.failure(e)
    }
    return Result.success(
        Destination.Conversation(
            sessionId = sessionId,
            roomId = safeRoomId,
            timelineParams = CreateTimelineParams.Focused(EventId(messageId)),
            alias = (roomIdOrAlias as? RoomIdOrAlias.Alias)?.roomAlias,
            joinServerNames = via,
            allowRoomTypeBasedReNavigation = true,
        )
    )
}

fun MatrixToLink.UserMention.toDestination(sessionId: SessionId, roomId: RoomId?) = Destination.UserDetails(
    sessionId = sessionId,
    userId = UserId(userId),
    roomId = roomId,
)

@Composable
fun matrixBodyDrawStyle(forComposer: Boolean = false): MatrixBodyDrawStyle {
    val mentionColor = MaterialTheme.scExposures.mentionBg
    val mentionHighlightColor = MaterialTheme.scExposures.mentionBgHighlight
    val onSurface = MaterialTheme.colorScheme.onSurface
    val onSurfaceVariant = MaterialTheme.colorScheme.onSurfaceVariant
    val sessionId = LocalSessionId.current
    return remember(
        mentionColor,
        mentionHighlightColor,
        onSurfaceVariant,
        sessionId,
        forComposer,
    ) {
        MatrixBodyDrawStyle(
            defaultForegroundColor = onSurface,
            drawBehindRoomMention = { position ->
                if (forComposer) {
                    return@MatrixBodyDrawStyle
                }
                drawInlineRoundRect(
                    position = position,
                    color = mentionHighlightColor,
                    cornerRadius = Dimens.Conversation.mentionBgRadius,
                    cornerRadiusOnLineBreak = Dimens.Conversation.mentionBgRadiusOnLineBreak,
                )
            },
            drawBehindUserMention = { mention, position ->
                if (mention.isAutoLink || forComposer) {
                    return@MatrixBodyDrawStyle
                }
                val color = if (sessionId?.value == mention.userId) {
                    mentionHighlightColor
                } else {
                    mentionColor
                }
                drawInlineRoundRect(
                    position = position,
                    color = color,
                    cornerRadius = Dimens.Conversation.mentionBgRadius,
                    cornerRadiusOnLineBreak = Dimens.Conversation.mentionBgRadiusOnLineBreak,
                )
            },
            drawBehindBlockQuote = { depth, position ->
                val barWidthDp = 4f
                drawRoundRect(
                    onSurfaceVariant,
                    topLeft = Offset((MessageFormatDefaults.blockIndention * (depth - 1)).toPx(), position.rect.top),
                    size = Size(barWidthDp * density, position.rect.height),
                    cornerRadius = CornerRadius(barWidthDp * density, barWidthDp * density),
                )
            },
            drawBehindDetailsSummaryFirstLine = { revealId, pos, state ->
                val rect = pos.rect
                // Use line height and available width as baseline size for triangle size
                val lineHeight = rect.size.height
                val triangleSideLength = lineHeight / 2f
                // * sqrt(3) / 2
                val triangleHeight = triangleSideLength * 0.8660254f
                val shortSidePadding = (triangleSideLength - triangleHeight) / 2
                val trianglePath = Path().apply {
                    if (revealId in state.expandedItems.value) {
                        // Already expanded => downward-facing triangle
                        moveTo(0f, shortSidePadding)
                        lineTo(triangleSideLength / 2, triangleSideLength - shortSidePadding)
                        lineTo(triangleSideLength, shortSidePadding)
                    } else {
                        moveTo(shortSidePadding, 0f)
                        lineTo(triangleSideLength - shortSidePadding, triangleSideLength / 2)
                        lineTo(shortSidePadding, triangleSideLength)
                    }
                    close()
                    val canvasPadding = (lineHeight - triangleSideLength) / 2
                    translate(
                        Offset(
                            if (pos.isRtl) {
                                rect.right - triangleSideLength + canvasPadding
                            } else {
                                rect.left
                            },
                            // Center in line height
                            rect.top + canvasPadding,
                        )
                    )
                }
                drawPath(trianglePath, onSurfaceVariant)
            },
        )
    }
}

fun DrawScope.drawInlineRoundRect(
    position: DrawPosition.InLine,
    color: Color,
    cornerRadius: Float,
    cornerRadiusOnLineBreak: Float,
) {
    val rect = position.rect
    val leftRadius = this.density * if (position.leftHasContinuation) {
        cornerRadiusOnLineBreak
    } else {
        cornerRadius
    }
    val rightRadius = this.density * if (position.rightHasContinuation) {
        cornerRadiusOnLineBreak
    } else {
        cornerRadius
    }
    drawIntoCanvas {
        val path = Path().apply {
            addRoundRect(
                RoundRect(
                    rect = rect,
                    topLeft = CornerRadius(leftRadius, leftRadius),
                    bottomLeft = CornerRadius(leftRadius, leftRadius),
                    topRight = CornerRadius(rightRadius, rightRadius),
                    bottomRight = CornerRadius(rightRadius, rightRadius),
                ),
            )
        }
        drawPath(path, color = color)
    }
}
