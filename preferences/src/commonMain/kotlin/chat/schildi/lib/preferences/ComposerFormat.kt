package chat.schildi.lib.preferences

enum class ComposerFormat {
    PLAIN,
    MARKDOWN,
    HTML,
}

fun String.toComposerFormatOrDefault() =
    try {
        ComposerFormat.valueOf(this)
    } catch (e: IllegalArgumentException) {
        ComposerFormat.valueOf(ScPrefs.PREFERRED_MESSAGE_FORMAT.defaultValue)
    }
