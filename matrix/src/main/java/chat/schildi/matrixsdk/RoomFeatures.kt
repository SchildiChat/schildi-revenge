package chat.schildi.matrixsdk

import kotlinx.serialization.Serializable

@Serializable
data class RoomFeaturesEvent(
    val content: RoomFeaturesContent?,
)


@Serializable
data class RoomFeaturesContent(
    val formatting: Map<String, Int>,
)
