package chat.schildi.revenge

import kotlinx.serialization.SerializationException
import kotlinx.serialization.json.Json

val PrettyJson = Json {
    prettyPrint = true
    prettyPrintIndent = "  "
}

fun String.toPrettyJson(onException: (SerializationException) -> Unit = {}): String {
    return try {
        PrettyJson.encodeToString(
            PrettyJson.parseToJsonElement(this)
        )
    } catch (e: SerializationException) {
        onException(e)
        this
    }
}
