package chat.schildi.revenge

import chat.schildi.revenge.actions.checkArguments
import chat.schildi.revenge.config.ScAppProfile
import chat.schildi.revenge.config.keybindings.Action
import co.touchlab.kermit.Logger
import co.touchlab.kermit.platformLogWriter
import chat.schildi.revenge.ipc.SingleInstance
import chat.schildi.revenge.model.DraftRepo
import chat.schildi.revenge.util.ExternalViewCache
import com.github.ajalt.clikt.core.CliktCommand
import com.github.ajalt.clikt.core.context
import com.github.ajalt.clikt.core.main
import com.github.ajalt.clikt.parameters.arguments.argument
import com.github.ajalt.clikt.parameters.arguments.multiple
import com.github.ajalt.clikt.parameters.options.flag
import com.github.ajalt.clikt.parameters.options.option
import kotlinx.coroutines.Dispatchers
import java.awt.Toolkit
import kotlin.system.exitProcess

fun main(args: Array<String>) {

    resolveAppProfile(args)

    Logger.setLogWriters(
        platformLogWriter(RevengeLogFormatter),
        createAppFileLogWriter(),
    )
    Runtime.getRuntime().addShutdownHook(Thread(::flushAppFileLogs, "SchildiLogShutdown"))

    Thread.setDefaultUncaughtExceptionHandler { thread, error ->
        logUncaughtException(thread, error)
        exitProcess(1)
    }
    logProcessStarted()

    ScAppProfile.name?.let { profile ->
        Logger.withTag("main").i("Launching with profile: $profile")
    }

    MainCommand().main(args)
}

private fun resolveAppProfile(args: Array<String>) {
    var profile: String? = null
    for (i in args.indices) {
        val arg = args[i]
        val name = when {
            arg == "--profile" && i + 1 < args.size -> args[i + 1]
            arg.startsWith("--profile=") -> arg.substringAfter('=')
            else -> null
        }
        if (name != null) {
            profile = name
            break
        }
    }
    if (profile != null) {
        if (!ScAppProfile.isValid(profile)) {
            System.err.println(
                "Invalid --profile name '$profile'. " +
                    "Allowed: start with a letter or digit, then letters, digits, '.', '_' or '-', max 64 characters."
            )
            exitProcess(2)
        }
        ScAppProfile.name = profile
    }
}

class MainCommand : CliktCommand("schildi-revenge") {
    val startInTray by option(help = "Start the application minimized").flag()
    val profile by option("--profile", help = "Launch as a separate instance with separate persistent storage and IPC")
    val command by argument("exec", help = "Send command to already running instance").multiple()
    init {
        context {
            readArgumentFile = null
        }
    }
    override fun run() {
        if (command.isEmpty()) {
            launchMainApp()
        } else {
            var allowLaunchFromCommand = false
            val joinedCommand = when {
                isSupportedUri(command) -> {
                    allowLaunchFromCommand = true
                    "${Action.Global.ConsumeLink.name} ${command.first()}"
                }
                else -> command.joinToString(separator = " ")
            }
            val success = SingleInstance.notifyExistingInstance(joinedCommand)
            if (!success && allowLaunchFromCommand) {
                Logger.withTag("main").i("Failed to pass action to running instance, trying to launch new")
                // We usually allow launching from command if it opens a new window, so force start-in-tray here
                // to avoid getting two windows
                launchMainApp(startInTray = true, initialCommand = joinedCommand)
            } else {
                exitProcess(if (success) 0 else 1)
            }
        }
    }

    private fun isSupportedUri(args: List<String>) = checkArguments(
        Action.Global.ConsumeLink,
        args = args,
        implicitArgs = emptyList(),
        validSessionIds = null,
    ) == null

    private fun launchMainApp(
        startInTray: Boolean = this.startInTray,
        initialCommand: String? = null,
    ) {
        SingleInstance.ensureSingleInstanceOrExit(
            openExistingInstance = initialCommand == null && !startInTray,
        )
        // X11 AWT derives WM_CLASS from the first caller's stack.
        Toolkit.getDefaultToolkit()
        DraftRepo.startPersistence()
        ExternalViewCache.clearAsync(ScCoroutines.scope(Dispatchers.IO, "ExternalViewCache"))
        ComposeApp.main(startInTray, initialCommand)
    }
}
