package chat.schildi.revenge.config

import ca.gosyer.appdirs.AppDirs

object ScAppProfile {
    var name: String? = null

    private val validName = Regex("^[A-Za-z0-9][A-Za-z0-9._-]{0,63}$")

    fun isValid(name: String) = validName.matches(name)

    val isDefaultProfile: Boolean
        get() = name == null
}

val ScAppDirs = AppDirs {
    appName = "SchildiChatRevenge" + (ScAppProfile.name?.let { "-$it" } ?: "")
}
