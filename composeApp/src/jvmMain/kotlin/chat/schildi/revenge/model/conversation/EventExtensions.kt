package chat.schildi.revenge.model.conversation

import io.element.android.libraries.matrix.api.timeline.item.event.CallNotifyContent
import io.element.android.libraries.matrix.api.timeline.item.event.EventContent
import io.element.android.libraries.matrix.api.timeline.item.event.FailedToParseMessageLikeContent
import io.element.android.libraries.matrix.api.timeline.item.event.FailedToParseStateContent
import io.element.android.libraries.matrix.api.timeline.item.event.LegacyCallInviteContent
import io.element.android.libraries.matrix.api.timeline.item.event.LiveLocationContent
import io.element.android.libraries.matrix.api.timeline.item.event.MessageContent
import io.element.android.libraries.matrix.api.timeline.item.event.PollContent
import io.element.android.libraries.matrix.api.timeline.item.event.ProfileChangeContent
import io.element.android.libraries.matrix.api.timeline.item.event.RedactedContent
import io.element.android.libraries.matrix.api.timeline.item.event.RoomMembershipContent
import io.element.android.libraries.matrix.api.timeline.item.event.StateContent
import io.element.android.libraries.matrix.api.timeline.item.event.StickerContent
import io.element.android.libraries.matrix.api.timeline.item.event.UnableToDecryptContent
import io.element.android.libraries.matrix.api.timeline.item.event.UnknownContent

fun EventContent.isStateEvent() = when (this) {
    is StateContent,
    is RoomMembershipContent,
    is ProfileChangeContent,
    is LiveLocationContent,
    is FailedToParseStateContent -> true
    is MessageContent,
    is RedactedContent,
    is StickerContent,
    is PollContent,
    is UnableToDecryptContent,
    is FailedToParseMessageLikeContent,
    LegacyCallInviteContent,
    is CallNotifyContent,
    is UnknownContent -> false
}

fun EventContent.matchesSearch(query: String) = when (this) {
    is MessageContent -> body.contains(query, ignoreCase = true)
    is StickerContent -> bestDescription.contains(query, ignoreCase = true)
    is PollContent -> question.contains(query, ignoreCase = true)
    else -> false
}
