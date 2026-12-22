package chat.schildi.revenge.model

import com.beeper.android.messageformat.markdown.MarkdownFeature
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.jsonPrimitive

// Some com.beeper.room_features state event definitions, compare mautrix-go/event/capabilities.go
object RoomFeatures {
    const val fullySupported = 2
    // TODO use these too
    const val roomMentionFeature = "at_room_mention"
    const val userLinkFeature = "user_link"
    const val customEmojiFeature = "custom_emoji"
    val roomMarkdownFeatureMap = mapOf(
        "bold" to MarkdownFeature.BOLD,
        "italic" to MarkdownFeature.ITALIC,
        "strikethrough" to MarkdownFeature.STRIKETHROUGH,
        "inline_code" to MarkdownFeature.INLINE_CODE,
        "code_block" to MarkdownFeature.CODE_BLOCK,
        "blockquote" to MarkdownFeature.BLOCKQUOTE,
        "inline_link" to MarkdownFeature.AUTOLINK,
        "unordered_list" to MarkdownFeature.UNORDERED_LIST,
        "ordered_list" to MarkdownFeature.ORDERED_LIST,
        "spoiler" to MarkdownFeature.SPOILER,
        "horizontal_line" to MarkdownFeature.HORIZONTAL_RULE,
        "headers" to MarkdownFeature.HEADING,
        "table" to MarkdownFeature.TABLE,
    )

    fun Map<String, Int>.toSupportedMarkdownFeatures() = mapNotNull { (k, v) ->
        if (v < fullySupported) {
            null
        } else {
            roomMarkdownFeatureMap[k]
        }
    }.let {
        if (MarkdownFeature.CODE_BLOCK in it) {
            it + MarkdownFeature.UNCLOSED_CODE_BLOCK
        } else {
            it
        }
    }.toSet()

    fun Map<String, Int>.hasFullFeatureSupport(
        feature: String,
        fallback: Int = fullySupported,
    ) = (get(feature) ?: fallback) >= fullySupported

    fun Map<String, Int>.allowRoomMentions() = hasFullFeatureSupport(roomMentionFeature)
    fun Map<String, Int>.allowUserMentions() = hasFullFeatureSupport(userLinkFeature)
    fun Map<String, Int>.allowCustomEmoji() = hasFullFeatureSupport(customEmojiFeature)
}
