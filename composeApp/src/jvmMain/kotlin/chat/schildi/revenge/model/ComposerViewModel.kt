package chat.schildi.revenge.model

import chat.schildi.matrixsdk.ImagePackImageSource
import chat.schildi.matrixsdk.ImagePackImageWithRawInfo
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.ClipboardAttachment
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.toStringHolder
import com.beeper.android.messageformat.InlineImageInfo
import com.beeper.android.messageformat.composer.MatrixMarkdownTextFieldState
import com.beeper.android.messageformat.markdown.ImagePackSource
import com.beeper.android.messageformat.markdown.MarkdownFeature
import com.beeper.android.messageformat.markdown.MatrixInlineEntity
import io.element.android.libraries.matrix.api.core.UserId
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.persistentListOf
import kotlinx.coroutines.flow.StateFlow
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

sealed interface ComposerSuggestion {
    val value: String
    val hint: ComposableStringHolder?
    val shouldAppendSpace: Boolean
    val previewImage: InlineImageInfo?
        get() = null
    val buildDraftEntity: ((start: Int, end: Int) -> MatrixInlineEntity)?
    val renderKey: String
}

data class ComposerUserMentionSuggestion(
    val userId: UserId,
    val displayName: String?,
) : ComposerSuggestion {
    override val shouldAppendSpace = true
    override val value: String
        get() = displayName ?: userId.value
    override val hint: ComposableStringHolder?
        get() = if (displayName == null) {
            null
        } else {
            userId.value.toStringHolder()
        }
    override val buildDraftEntity: ((start: Int, end: Int) -> MatrixInlineEntity) = { start, end ->
        MatrixInlineEntity.UserMention(start = start, end = end, userId = userId.value, contentText = displayName)
    }
    override val renderKey = "u/$userId"
}

data object ComposerRoomMentionSuggestion : ComposerSuggestion {
    override val shouldAppendSpace = true
    override val value = "@room"
    override val hint: ComposableStringHolder? = null
    override val buildDraftEntity: ((start: Int, end: Int) -> MatrixInlineEntity) = { start, end ->
        MatrixInlineEntity.RoomMention(start = start, end = end)
    }
    override val renderKey = "@room"
}

data class ComposerEmojiSuggestion(
    override val value: String,
    val aliases: List<String>,
    val description: String?,
) : ComposerSuggestion {
    override val shouldAppendSpace = false
    override val hint: ComposableStringHolder? = description?.toStringHolder()
    override val renderKey = "emoji/$value"
    override val buildDraftEntity = null
}

data class ComposerCustomEmoteSuggestion(
    val source: ImagePackImageSource,
    val shortcode: String,
    val image: ImagePackImageWithRawInfo,
) : ComposerSuggestion {
    override val shouldAppendSpace = false
    override val hint = listOfNotNull(
        image.body,
        source.info?.displayName,
    ).takeIf { it.isNotEmpty() }?.joinToString(separator = " | ")?.toStringHolder()
    override val value = ":$shortcode:"
    override val previewImage = InlineImageInfo(
        image.url,
        isEmote = true,
        width = image.info?.jsonObject?.get("w")?.jsonPrimitive?.intOrNull,
        height = image.info?.jsonObject?.get("h")?.jsonPrimitive?.intOrNull,
        title = shortcode,
        alt = image.body,
    )
    override val buildDraftEntity: ((start: Int, end: Int) -> MatrixInlineEntity) = { start, end ->
        MatrixInlineEntity.InlineImage(
            start = start,
            end = end,
            image = previewImage,
            pack = ImagePackSource(
                roomId = source.packSource.roomId.value,
                stateKey = source.packSource.stateKey,
                usage = source.info?.usage,
            ),
            packInfo = image.info?.let { Json.encodeToString(it) },
        )
    }
    override val renderKey = "emote/${source.packSource.roomId}/${source.packSource.stateKey}/$shortcode"
}

data class ComposerSuggestionsState(
    val suggestions: ImmutableList<ComposerSuggestion> = persistentListOf(),
    val selectedSuggestion: ComposerSuggestion? = null,
)

data class ComposerRoomInfo(
    val isEncrypted: Boolean?,
    val isPublic: Boolean?,
    val canSendStickers: Boolean,
)

interface ComposerViewModel {
    val composerState: StateFlow<ComposerState>
    val textFieldState: StateFlow<MatrixMarkdownTextFieldState>
    val isSendInProgress: StateFlow<Boolean>
    val isLoadingAttachment: StateFlow<Boolean>
    val composerSuggestions: StateFlow<ComposerSuggestionsState>
    val composerRoomInfo: StateFlow<ComposerRoomInfo?>
    val roomMarkdownFeatures: StateFlow<Set<MarkdownFeature>>
    val canPingRoom: StateFlow<Boolean>
    fun onComposerUpdate(auxState: DraftAuxState)
    fun toggleStickerMode()
    fun sendMessage(context: ActionContext): ActionResult
    fun attachFile(context: ActionContext, path: String): Boolean
    fun launchAttachmentPicker(context: ActionContext): ActionResult
    fun pasteAttachment(context: ActionContext, read: () -> ClipboardAttachment?): ActionResult
    fun clearAttachment(): ActionResult
    fun clearComposer(clearHistory: Boolean = false): ActionResult
    fun onConfirmSuggestion(suggestion: ComposerSuggestion): Boolean
}
