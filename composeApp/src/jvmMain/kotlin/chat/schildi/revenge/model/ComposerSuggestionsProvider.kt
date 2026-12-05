package chat.schildi.revenge.model

import chat.schildi.matrixsdk.ImagePackImageSource
import chat.schildi.matrixsdk.ImagePackWithSource
import chat.schildi.revenge.actions.UserIdSuggestionsProvider
import chat.schildi.revenge.compose.util.EmojiUtil.containsOnlyEmojis
import chat.schildi.revenge.compose.util.EmojiUtil.findSingleEmoji
import io.element.android.libraries.matrix.api.room.RoomMembershipState
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import org.kodein.emoji.Emoji
import org.kodein.emoji.list
import org.matrix.rustcomponents.sdk.RecentEmoji

private val emojiCatalog by lazy {
    Emoji.list().map { ComposerEmojiSuggestion(it.details.string, it.details.aliases, it.details.description) }
}

private val SUGGESTED_EMOJIS = arrayOf(
    "\uD83D\uDC4D", "\uD83D\uDC4E", "❤️", "👏", "😂", "🐢"
)

class ComposerSuggestionsProvider(
    queryFlow: Flow<ComposerState>,
    userIdSuggestionsProvider: UserIdSuggestionsProvider,
    canPingRoomFlow: Flow<Boolean>,
    imagePackFlow: Flow<List<ImagePackWithSource>?>,
    recentEmojiFlow: Flow<List<RecentEmoji>>,
) {
    private val rawSuggestions = combine(
        queryFlow,
        userIdSuggestionsProvider.userIdInRoomSuggestions,
        canPingRoomFlow,
        imagePackFlow,
        recentEmojiFlow,
    ) { query, userIds, canPingRoom, imagePacks, recentEmojis ->
        if (query !is DraftValue) {
            return@combine ComposerSuggestionsState()
        }
        val currentCompletionEntity = query.getCurrentCompletionEntity()?.text
            ?: return@combine ComposerSuggestionsState()
        when {
            currentCompletionEntity.startsWith("@") && query.allowsMention -> {
                val search = currentCompletionEntity.substring(1)
                // Mentions
                val userSuggestions = userIds
                    .filter {
                        if (it.membership != RoomMembershipState.JOIN) return@filter false
                        it.userId.value.contains(search, ignoreCase = true) ||
                                // Allow @displayName as well
                                it.displayName?.contains(search, ignoreCase = true) == true
                    }
                    .map { ComposerUserMentionSuggestion(it.userId, it.displayName) }
                val roomSuggestions = if (canPingRoom &&
                    ComposerRoomMentionSuggestion.value.startsWith(currentCompletionEntity)
                ) {
                    listOf(ComposerRoomMentionSuggestion)
                } else {
                    emptyList()
                }
                ComposerSuggestionsState(
                    suggestions = (userSuggestions + roomSuggestions).toImmutableList(),
                )
            }
            currentCompletionEntity.startsWith(":") && query.allowsCustomEmote ||
                query.type == DraftType.STICKER ||
                query.type == DraftType.REACTION -> {
                val shortcodePrefix = currentCompletionEntity.removePrefix(":")

                // Recent emojis
                if (query.allowsCustomEmote && shortcodePrefix.isBlank()) {
                    val recentSuggestions = recentEmojis.mapNotNull { (emoji, _) ->
                        recentEmojiSuggestion(emoji)
                    }.distinctBy { it.value }
                    val suggestions = if (recentSuggestions.size < SUGGESTED_EMOJIS.size) {
                        val builtInSuggestions = SUGGESTED_EMOJIS.mapNotNull(::recentEmojiSuggestion)
                        (recentSuggestions + builtInSuggestions).distinctBy { it.value }
                    } else {
                        recentSuggestions
                    }
                    return@combine ComposerSuggestionsState(suggestions.toImmutableList())
                }

                // Emojis
                val emojiSuggestion = if (query.allowsCustomEmote) {
                    emojiCatalog.filter { it.aliases.any { it.contains(shortcodePrefix, ignoreCase = true) } }
                } else {
                    emptyList()
                }
                // Custom emotes / stickers
                val customEmoteSuggestions = imagePacks?.flatMap { (pack, source) ->
                    if (query.allowsCustomEmote && pack.supportsCustomEmoji ||
                        query.type == DraftType.STICKER && pack.supportsSticker) {
                        pack.images.toList().filter { (shortcode, image) ->
                            shortcode.contains(shortcodePrefix, ignoreCase = true)
                                    || image.body?.contains(shortcodePrefix, ignoreCase = true) == true
                        }.map {
                            ComposerCustomEmoteSuggestion(
                                ImagePackImageSource(source, pack.pack),
                                it.first,
                                it.second
                            )
                        }
                    } else {
                        emptyList()
                    }
                }.orEmpty()
                // Combined
                val usageCounts = recentEmojis.associate { it.emoji to it.count }
                val byUsage = compareByDescending<ComposerSuggestion> {
                    if (it is ComposerEmojiSuggestion) usageCounts[it.value] ?: 0uL else 0uL
                }
                val suggestionsSorted = (emojiSuggestion + customEmoteSuggestions).sortedWith(byUsage.thenBy {
                    val keys = when (it) {
                        is ComposerCustomEmoteSuggestion -> listOfNotNull(it.shortcode, it.image.body)
                        is ComposerEmojiSuggestion -> it.aliases
                        else -> emptyList()
                    }
                    keys.minOf {
                        it.indexOf(shortcodePrefix).takeIf { it >= 0 } ?: Int.MAX_VALUE
                    }
                })
                ComposerSuggestionsState(suggestionsSorted.toImmutableList())
            }
            else -> ComposerSuggestionsState()
        }
    }.flowOn(Dispatchers.Default)

    val currentSelection = MutableStateFlow<ComposerSuggestion?>(null)

    val suggestionsState = combine(
        rawSuggestions,
        currentSelection,
    ) { state, selection ->
        state.copy(
            // Ensure this selection is still relevant by looking up again, clearing if no longer applicable
            selectedSuggestion = selection?.let { selected ->
                state.suggestions.firstOrNull { it.renderKey == selected.renderKey }.also {
                    if (it == null) {
                        currentSelection.compareAndSet(selection, null)
                    }
                }
            }
        )
    }.flowOn(Dispatchers.Default)
}

data class CompletionEntity(
    val start: Int,
    val end: Int,
    val text: String,
) {
    val range: IntRange
        get() = IntRange(start, end-1)
}

fun DraftValue.getCurrentCompletionEntity(): CompletionEntity? {
    // Don't suggest completions if we're in a draft span already
    if (textContent.entities.any { it.end == textSelection.start || it.textRange.intersects(textSelection) }) {
        return null
    }
    if (type == DraftType.REACTION && textContent.text.isBlank()) {
        return CompletionEntity(0, textContent.text.length, "")
    }
    val cursor = textSelection.max
    if (cursor <= 0) return null
    val textBeforeCursor = textContent.text.substring(0, cursor)
    if (textBeforeCursor.isBlank()) {
        return null
    }
    val startIndex = if (textSelection.min != cursor) {
        textSelection.min
    } else {
        val lastWhitespace = textBeforeCursor.indexOfLast { it.isWhitespace() }
        lastWhitespace + 1
    }
    val completionText = textContent.text.substring(startIndex, cursor)
    if (completionText.isBlank()) {
        return null
    }
    return CompletionEntity(startIndex, cursor, completionText)
}

private fun recentEmojiSuggestion(value: String): ComposerEmojiSuggestion? {
    val details = value.findSingleEmoji()?.details
    if (details == null && (value.isBlank() || !value.containsOnlyEmojis())) return null

    val description = details?.description ?: value.takeIf { it.codePointCount(0, it.length) == 1 }
        ?.let { Character.getName(it.codePointAt(0)) }
        ?.lowercase()
        ?.replaceFirstChar { it.titlecase() }
    return ComposerEmojiSuggestion(value, details?.aliases.orEmpty(), description)
}
