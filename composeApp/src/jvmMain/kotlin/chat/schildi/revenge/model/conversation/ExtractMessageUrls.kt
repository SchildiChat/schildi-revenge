package chat.schildi.revenge.model.conversation

import com.beeper.android.messageformat.MatrixBodyAnnotations
import com.beeper.android.messageformat.MatrixBodyParseResult
import com.beeper.android.messageformat.MatrixToLink
import kotlinx.serialization.json.Json

// Pre-parsed doesn't attach LinkAnnotation.Url *yet* since that would hold text style,
// so use internal string annotation at this stage.
fun MatrixBodyParseResult.extractWebUrls(): List<String> = text.getStringAnnotations(
    MatrixBodyAnnotations.WEB_LINK,
    0,
    text.length
).map {
    it.item
}

fun MatrixBodyParseResult.firstPreviewUrl(requireExplicitHttps: Boolean, allowList: List<String>? = null): String? =
    extractWebUrls().firstOrNull {
        if (allowList == null) {
            !requireExplicitHttps || it.startsWith("https://")
        } else {
            it in allowList
        }
    }

fun MatrixBodyParseResult.extractAllLinksInOrder(): List<Pair<String, String?>> {
    return text.getStringAnnotations(0, text.length).mapNotNull {
        when (it.tag) {
            MatrixBodyAnnotations.ROOM_LINK,
            MatrixBodyAnnotations.MESSAGE_LINK,
            MatrixBodyAnnotations.USER_MENTION -> {
                val parsed = try {
                    Json.decodeFromString<MatrixToLink>(it.item)
                } catch (_: Exception) {
                    return@mapNotNull null
                }
                parsed.rawUrl to when (parsed) {
                    is MatrixToLink.UserMention -> parsed.userId
                    is MatrixToLink.RoomLink -> parsed.roomId
                    is MatrixToLink.MessageLink -> "${parsed.roomId}/${parsed.messageId}"
                }
            }
            MatrixBodyAnnotations.WEB_LINK -> it.item to null
            else -> null
        }
    }
}

fun MatrixBodyParseResult.extractMatrixLinks(): List<MatrixToLink> {
    return (
        text.getStringAnnotations(
            MatrixBodyAnnotations.ROOM_LINK,
            0,
            text.length
        ) +
                text.getStringAnnotations(
                    MatrixBodyAnnotations.MESSAGE_LINK,
                    0,
                    text.length
                ) +
                text.getStringAnnotations(
                    MatrixBodyAnnotations.USER_MENTION,
                    0,
                    text.length
                )
    ).mapNotNull {
        try {
            Json.decodeFromString<MatrixToLink>(it.item)
        } catch (_: Exception) {
            null
        }
    }
}
