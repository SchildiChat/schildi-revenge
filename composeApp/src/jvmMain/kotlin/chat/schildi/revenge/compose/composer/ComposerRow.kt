package chat.schildi.revenge.compose.composer

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandHorizontally
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkHorizontally
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.InputTransformation
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Clear
import androidx.compose.material.icons.filled.CrueltyFree
import androidx.compose.material.icons.filled.NoEncryption
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.revenge.preferences.value
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.MessageFormatDefaults
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.currentActionContext
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.platformReceiveComposerContent
import chat.schildi.revenge.compose.components.ScIconButton
import chat.schildi.revenge.compose.components.WithTooltip
import chat.schildi.revenge.compose.destination.conversation.event.message.ReplyContent
import chat.schildi.revenge.compose.destination.conversation.event.message.TextLikeMessageContent
import chat.schildi.revenge.compose.focus.keyFocusable
import chat.schildi.revenge.model.Attachment
import chat.schildi.lib.preferences.ComposerFormat
import chat.schildi.lib.preferences.toComposerFormatOrDefault
import chat.schildi.revenge.actions.LocalKeyboardActionHandler
import chat.schildi.revenge.compose.components.thenIf
import chat.schildi.revenge.compose.destination.conversation.event.message.MessageRenderContext
import chat.schildi.revenge.compose.destination.conversation.event.message.toInlineContent
import chat.schildi.revenge.compose.util.insertAtCursor
import chat.schildi.revenge.matrixBodyDrawStyle
import chat.schildi.revenge.matrixBodyFormatter
import chat.schildi.revenge.model.ComposerRoomInfo
import chat.schildi.revenge.model.ComposerState
import chat.schildi.revenge.model.ComposerViewModel
import chat.schildi.revenge.model.DraftType
import chat.schildi.revenge.model.DraftValue
import chat.schildi.revenge.model.toFormattedDraft
import chat.schildi.theme.LocalMessageStyle
import chat.schildi.theme.scExposures
import com.beeper.android.messageformat.MatrixBodyParseResult
import com.beeper.android.messageformat.composer.MatrixMarkdownTextField
import com.beeper.android.messageformat.markdown.MarkdownFeature
import com.beeper.android.messageformat.rememberMatrixFormatInteractionState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_add_attachment
import shire.res.generated.resources.action_clear_reply
import shire.res.generated.resources.action_send
import shire.res.generated.resources.hint_composer_audio_caption
import shire.res.generated.resources.hint_composer_caption
import shire.res.generated.resources.hint_composer_edit
import shire.res.generated.resources.hint_composer_edit_caption
import shire.res.generated.resources.hint_composer_emote
import shire.res.generated.resources.hint_composer_file_caption
import shire.res.generated.resources.hint_composer_format_html
import shire.res.generated.resources.hint_composer_format_markdown
import shire.res.generated.resources.hint_composer_format_plain
import shire.res.generated.resources.hint_composer_image_caption
import shire.res.generated.resources.hint_composer_missing_send_permission
import shire.res.generated.resources.hint_composer_notice
import shire.res.generated.resources.hint_composer_reaction
import shire.res.generated.resources.hint_composer_shortcode
import shire.res.generated.resources.hint_composer_sticker
import shire.res.generated.resources.hint_composer_text
import shire.res.generated.resources.hint_composer_video_caption
import shire.res.generated.resources.hint_not_encrypted
import shire.res.generated.resources.hint_public_room
import kotlin.math.min

@Composable
fun ComposerRow(viewModel: ComposerViewModel, modifier: Modifier = Modifier) {
    when (val draftState = viewModel.composerState.collectAsState().value) {
        is DraftValue -> ComposerRow(draftState, viewModel, modifier)
        is ComposerState.ComposerLessTimeline -> {}
        is ComposerState.NoSendPermission -> BlockedComposer(stringResource(Res.string.hint_composer_missing_send_permission))
    }
}

@Composable
fun ComposerRow(
    draftState: DraftValue,
    viewModel: ComposerViewModel,
    modifier: Modifier = Modifier
) {
    val suggestionsState = viewModel.composerSuggestions.collectAsState().value
    val composerInfo = viewModel.composerRoomInfo.collectAsState().value
    val isSendInProgress = viewModel.isSendInProgress.collectAsState().value
    val isLoadingAttachment = viewModel.isLoadingAttachment.collectAsState().value
    Column(modifier) {
        ComposerSuggestions(
            suggestionsState,
            viewModel::onConfirmSuggestion,
            modifier = Modifier.heightIn(max = 200.dp),
        )
        draftState.inReplyTo?.let { inReplyTo ->
            Row(Modifier.padding(horizontal = Dimens.windowPadding), verticalAlignment = Alignment.CenterVertically) {
                ReplyContent(
                    inReplyTo,
                    null,
                    Modifier.weight(1f),
                    MessageRenderContext.COMPOSER_IN_REPLY_TO,
                )
                ClearButton(Modifier.padding(start = Dimens.horizontalItemPadding)) {
                    viewModel.onComposerUpdate(draftState.auxState.copy(inReplyTo = null))
                }
            }
        }
        ComposerAttachment(draftState.attachment, isLoadingAttachment, viewModel::clearAttachment)
        val bodyValidationError = remember(draftState.rawBody) { draftState.bodyValidationError() }
        if (bodyValidationError != null) {
            Text(
                bodyValidationError,
                color = MaterialTheme.colorScheme.error,
            )
        }
        Row(
            verticalAlignment = Alignment.Bottom,
        ) {
            val actionContext = currentActionContext()
            AnimatedVisibility(
                draftState.canAddAttachment(),
                enter = fadeIn(Dimens.tweenMedium()) + expandHorizontally(Dimens.tweenMedium()),
                exit = fadeOut(Dimens.tweenMedium()) + shrinkHorizontally(Dimens.tweenMedium()),
            ) {
                WithTooltip(stringResource(Res.string.action_add_attachment)) {
                    ScIconButton(
                        onClick = { viewModel.launchAttachmentPicker(actionContext) },
                        enabled = !isSendInProgress,
                        minWidth = Dimens.Conversation.Composer.buttonWidth,
                        minHeight = Dimens.Conversation.Composer.buttonHeight,
                    ) {
                        val color = animateColorAsState(
                            if (isSendInProgress)
                                MaterialTheme.colorScheme.tertiary
                            else
                                MaterialTheme.colorScheme.onSurface,
                        ).value
                        Icon(
                            Icons.Default.Add,
                            stringResource(Res.string.action_add_attachment),
                            tint = color,
                        )
                    }
                }
            }
            val formatSetting = ScPrefs.PREFERRED_MESSAGE_FORMAT.value().toComposerFormatOrDefault()
            val format = draftState.formatOverride ?: formatSetting
            val markdownFeatures = viewModel.roomMarkdownFeatures.collectAsState().value
            val canPingRoom = viewModel.canPingRoom.collectAsState().value
            if (ScPrefs.FORMATTED_COMPOSER_PREVIEW.value() && format != ComposerFormat.PLAIN) {
                val content = formattedMessagePreview(draftState, format, markdownFeatures)
                TextLikeMessageContent(
                    content,
                    rememberMatrixFormatInteractionState(content),
                    Modifier
                        .fillMaxWidth(fraction = 0.4f)
                        .padding(horizontal = Dimens.horizontalItemPadding)
                        .border(1.dp, MaterialTheme.scExposures.accentColor, Dimens.Conversation.messageBubbleShape)
                        .padding(Dimens.Conversation.messageBubbleInnerPadding),
                )
            }
            var isFocused by remember { mutableStateOf(false) }
            val keyboardPrimary by LocalKeyboardActionHandler.current.keyboardPrimary.collectAsState()
            val maxLinesFocused = ScPrefs.COMPOSER_MAX_LINES.value()
            val maxLinesUnfocused = ScPrefs.COMPOSER_MAX_LINES_UNFOCUSED.value()

            val textColor = MaterialTheme.colorScheme.onSurface
            val baseTextStyle = LocalMessageStyle.current.textStyle
            val textStyle = baseTextStyle.copy(
                color = textColor,
                fontFamily = if (format == ComposerFormat.HTML) FontFamily.Monospace else baseTextStyle.fontFamily,
            )
            val textFieldState = viewModel.textFieldState.collectAsState().value
            MatrixMarkdownTextField(
                state = textFieldState,
                features = if (format == ComposerFormat.MARKDOWN) markdownFeatures else emptySet(),
                inputTransformation = if (isSendInProgress) rejectAllInput else null,
                allowFormattedPaste = format == ComposerFormat.MARKDOWN,
                allowPasteRoomMentions = canPingRoom,
                modifier = Modifier
                    .weight(1f)
                    .background(MaterialTheme.colorScheme.surface, Dimens.Conversation.Composer.shape)
                    .keyFocusable(role = FocusRole.MESSAGE_COMPOSER, shape = Dimens.Conversation.Composer.shape) {
                        resolveFocusableBorderColor(
                            keyboard = MaterialTheme.colorScheme.onSurface,
                            none = if (isFocused && keyboardPrimary) {
                                MaterialTheme.colorScheme.outline
                            } else {
                                MaterialTheme.colorScheme.outlineVariant
                            },
                        )
                    }
                    .onFocusChanged {
                        isFocused = it.isFocused
                    }
                    .thenIf(!isSendInProgress) {
                        platformReceiveComposerContent(
                            onPasteHtml = if (format == ComposerFormat.HTML) textFieldState::insertAtCursor else null,
                            onAttachment = { read ->
                                !isLoadingAttachment && viewModel.pasteAttachment(actionContext, read) is ActionResult.Success
                            },
                        )
                    },
                keyboardOptions = KeyboardOptions(
                    capitalization = KeyboardCapitalization.Sentences,
                ),
                lineLimits = TextFieldLineLimits.MultiLine(
                    maxHeightInLines = if (isFocused) {
                        maxLinesFocused
                    } else {
                        min(maxLinesUnfocused, maxLinesFocused)
                    }
                ),
                textStyle = textStyle,
                preFormatStyle = MessageFormatDefaults.composerParseStyle,
                formatter = matrixBodyFormatter(forComposer = true),
                drawStyle = matrixBodyDrawStyle(forComposer = true),
                cursorBrush = SolidColor(MaterialTheme.colorScheme.onSurface),
                placeholder = { ComposerPlaceholder(draftState, composerInfo, formatSetting, baseTextStyle) },
                inlineContent = { result ->
                    result.toInlineContent(textStyle, textColor)
                },
                decorator = { content ->
                    Column(
                        modifier = Modifier
                            .heightIn(min = Dimens.Conversation.Composer.minHeight)
                            .padding(Dimens.Conversation.Composer.innerPadding),
                        verticalArrangement = Arrangement.Center,
                    ) {
                        val cachedType = remember { mutableStateOf(draftState.type) }
                        AnimatedVisibility(
                            draftState.type.needsComposerLabel(),
                            enter = expandVertically(Dimens.tween()) + fadeIn(Dimens.tween()),
                            exit = shrinkVertically(Dimens.tween()) + fadeOut(Dimens.tween()),
                        ) {
                            val effectiveType = draftState.type.takeIf { it.needsComposerLabel() } ?: cachedType.value
                            SideEffect(effectiveType) {
                                cachedType.value = effectiveType
                            }
                            ComposerHint(effectiveType, draftState.customEventType, draftState.stateKey)
                        }
                        content()
                    }
                },
            )
            AnimatedVisibility(
                draftState.type == DraftType.STICKER ||
                        draftState.type == DraftType.TEXT && composerInfo?.canSendStickers == true &&
                                (draftState.isEmpty() || draftState.isValidSticker),
                enter = fadeIn(Dimens.tweenMedium()) + expandHorizontally(Dimens.tweenMedium()),
                exit = fadeOut(Dimens.tweenMedium()) + shrinkHorizontally(Dimens.tweenMedium()),
            ) {
                WithTooltip(stringResource(Res.string.hint_composer_sticker)) {
                    ScIconButton(
                        onClick = { viewModel.toggleStickerMode() },
                        enabled = !isSendInProgress,
                        minWidth = Dimens.Conversation.Composer.buttonWidth,
                        minHeight = Dimens.Conversation.Composer.buttonHeight,
                    ) {
                        val color = animateColorAsState(
                            if (draftState.type == DraftType.STICKER)
                                MaterialTheme.scExposures.accentColor
                            else
                                MaterialTheme.colorScheme.onSurface,
                        ).value
                        Icon(
                            Icons.Default.CrueltyFree,
                            stringResource(Res.string.hint_composer_sticker),
                            tint = color,
                        )
                    }
                }
            }
            AnimatedContent(isSendInProgress) { sending ->
                if (sending) {
                    Box(Modifier.minimumInteractiveComponentSize(), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(32.dp),
                            color = MaterialTheme.scExposures.accentColor,
                        )
                    }
                } else if (draftState.type.needsClearButton() && draftState.isEmpty()) {
                    ClearButton(onClick = viewModel::clearComposer)
                } else {
                    SendButton(
                        enabled = draftState.canSend() && !isSendInProgress && bodyValidationError == null,
                        onClick = { viewModel.sendMessage(actionContext) }
                    )
                }
            }
        }
    }
}

// Input transformation that doesn't allow any edits, so we don't have to mark the composer as read-only
// or disabled which would hide the keyboard for a moment
private val rejectAllInput = InputTransformation { revertAllChanges() }

private fun DraftType.needsClearButton() = when (this) {
    // Default composer type
    DraftType.TEXT,
    // Can be cleared via dedicated UI already
    DraftType.ATTACHMENT,
    DraftType.STICKER -> false
    // Non-standard composer types, non-keyboard users may get lost without clear button
    DraftType.EDIT,
    DraftType.EDIT_CAPTION,
    DraftType.NOTICE,
    DraftType.EMOTE,
    DraftType.REACTION,
    DraftType.CUSTOM_EVENT,
    DraftType.CUSTOM_STATE_EVENT -> true
}

private fun DraftType.needsComposerLabel() = when (this) {
    DraftType.TEXT,
    DraftType.ATTACHMENT -> false
    else -> true
}

private fun DraftType.needsPrivacyIndicator() = when (this) {
    DraftType.TEXT,
    DraftType.NOTICE,
    DraftType.EMOTE,
    DraftType.ATTACHMENT -> true
    DraftType.EDIT,
    DraftType.EDIT_CAPTION,
    DraftType.REACTION,
    DraftType.STICKER,
    DraftType.CUSTOM_EVENT,
    DraftType.CUSTOM_STATE_EVENT -> false
}

@Composable
private fun BlockedComposer(reason: String, modifier: Modifier = Modifier) {
    Box(
        modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = Dimens.horizontalItemPaddingBig, vertical = Dimens.listPaddingBig),
        contentAlignment = Alignment.Center,
    ) {
        Text(reason)
    }
}

@Composable
private fun String.appendComposerFormat(
    preferred: ComposerFormat,
    forced: ComposerFormat?,
): String {
    val host = this
    if (forced != null || preferred == ComposerFormat.MARKDOWN) {
        return host
    }
    return buildString {
        append(host)
        append(" (")
        append(
            when (forced ?: preferred) {
                ComposerFormat.PLAIN -> stringResource(Res.string.hint_composer_format_plain)
                ComposerFormat.MARKDOWN -> stringResource(Res.string.hint_composer_format_markdown)
                ComposerFormat.HTML -> stringResource(Res.string.hint_composer_format_html)
            }
        )
        append(")")
    }
}

@Composable
private fun ComposerHint(
    type: DraftType,
    customEventType: String?,
    stateKey: String?
) {
    if (!type.needsComposerLabel()) {
        return
    }
    val hint = when (type) {
        DraftType.TEXT -> stringResource(Res.string.hint_composer_text)
        DraftType.NOTICE -> stringResource(Res.string.hint_composer_notice)
        DraftType.EMOTE -> stringResource(Res.string.hint_composer_emote)
        DraftType.EDIT -> stringResource(Res.string.hint_composer_edit)
        DraftType.EDIT_CAPTION -> stringResource(Res.string.hint_composer_edit_caption)

        DraftType.REACTION -> stringResource(Res.string.hint_composer_reaction)
        DraftType.STICKER -> stringResource(Res.string.hint_composer_sticker)
        DraftType.ATTACHMENT -> stringResource(Res.string.hint_composer_caption)

        DraftType.CUSTOM_EVENT -> customEventType ?: ""
        DraftType.CUSTOM_STATE_EVENT -> {
            if (stateKey == null) {
                customEventType ?: ""
            } else {
                buildString {
                    append(customEventType ?: "")
                    append(" ")
                    append(stateKey)
                }
            }
        }
    }
    val hintColor = animateColorAsState(
        when (type) {
            DraftType.TEXT,
            DraftType.ATTACHMENT,
            DraftType.EDIT,
            DraftType.EDIT_CAPTION -> MaterialTheme.colorScheme.onSurfaceVariant

            DraftType.STICKER,
            DraftType.REACTION -> MaterialTheme.scExposures.reactHint

            DraftType.NOTICE,
            DraftType.EMOTE,
            DraftType.CUSTOM_EVENT,
            DraftType.CUSTOM_STATE_EVENT -> MaterialTheme.scExposures.customEventHint
        }
    ).value
    Text(
        hint,
        color = hintColor,
        style = MaterialTheme.typography.labelSmall
    )
}

@Composable
private fun ComposerPlaceholder(
    draftState: DraftValue,
    composerInfo: ComposerRoomInfo?,
    formatSetting: ComposerFormat,
    style: TextStyle = LocalTextStyle.current,
) {
    val hint = when (draftState.type) {
        DraftType.NOTICE,
        DraftType.EDIT,
        DraftType.TEXT -> stringResource(Res.string.hint_composer_text)
        DraftType.EDIT_CAPTION,
        DraftType.ATTACHMENT -> when (draftState.attachment) {
            is Attachment.Audio -> stringResource(Res.string.hint_composer_audio_caption)
            is Attachment.Generic -> stringResource(Res.string.hint_composer_file_caption)
            is Attachment.Image -> stringResource(Res.string.hint_composer_image_caption)
            is Attachment.Video -> stringResource(Res.string.hint_composer_video_caption)
            null -> stringResource(Res.string.hint_composer_caption)
        }

        DraftType.REACTION,
        DraftType.STICKER -> stringResource(Res.string.hint_composer_shortcode)

        else -> null
    }?.appendComposerFormat(formatSetting, draftState.formatOverride)
    Row(
        horizontalArrangement = Dimens.horizontalArrangement,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (draftState.type.needsPrivacyIndicator()) {
            RoomPrivacyIndicator(composerInfo)
        }
        if (hint != null) {
            Text(
                hint,
                style = style,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
fun RoomPrivacyIndicator(
    composerInfo: ComposerRoomInfo?,
    hintColor: Color = Color.Unspecified,
) {
    val tint = if (hintColor == Color.Unspecified) {
        MaterialTheme.colorScheme.onSurfaceVariant
    } else {
        hintColor
    }
    if (composerInfo?.isPublic == true) {
        Icon(
            Icons.Outlined.Public,
            stringResource(Res.string.hint_public_room),
            Modifier.size(12.dp),
            tint = tint,
        )
    } else if (composerInfo?.isEncrypted != true) {
        Icon(
            Icons.Default.NoEncryption,
            stringResource(Res.string.hint_not_encrypted),
            Modifier.size(12.dp),
            tint = tint,
        )
    }
}

@Composable
fun SendButton(enabled: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val color = animateColorAsState(
        if (enabled)
            MaterialTheme.scExposures.accentColor
        else
            MaterialTheme.colorScheme.onSurfaceVariant
    )
    IconButton(onClick = onClick, enabled = enabled, modifier = modifier) {
        Icon(
            Icons.AutoMirrored.Default.Send,
            stringResource(Res.string.action_send),
            tint = color.value,
        )
    }
}

@Composable
fun ClearButton(modifier: Modifier = Modifier, onClick: () -> Unit) {
    IconButton(onClick = onClick, modifier = modifier) {
        Icon(
            Icons.Default.Clear,
            stringResource(Res.string.action_clear_reply),
            tint = MaterialTheme.colorScheme.onSurface,
        )
    }
}

@Composable
fun formattedMessagePreview(
    draft: DraftValue,
    format: ComposerFormat,
    formattingFeatures: Set<MarkdownFeature>,
): MatrixBodyParseResult {
    val preview = remember { mutableStateOf<MatrixBodyParseResult?>(null) }
    val editorContent = draft.textContent
    val rawBody = editorContent.text.trim()
    LaunchedEffect(editorContent, format, formattingFeatures) {
        withContext(Dispatchers.IO) {
            val parser = MessageFormatDefaults.parser
            val parseStyle = MessageFormatDefaults.composerParseStyle
            val parsedDraft = editorContent.toFormattedDraft(format, formattingFeatures)
            preview.value = parsedDraft.formattedBody?.let {
                parser.parseHtml(it, parseStyle, allowRoomMention = parsedDraft.mentionsRoom)
            } ?: parser.parsePlaintext(parsedDraft.body, parseStyle, allowRoomMention = parsedDraft.mentionsRoom)
        }
    }
    return preview.value ?: MatrixBodyParseResult(rawBody)
}
