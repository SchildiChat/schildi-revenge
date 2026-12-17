package chat.schildi.revenge

import chat.schildi.matrixsdk.StaticRevengeSdkConfig
import chat.schildi.matrixsdk.clientCreationSettingsFlow
import chat.schildi.revenge.preferences.RevengePrefs
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.revenge.actions.KeyboardActionHandler
import chat.schildi.revenge.actions.VerificationRequestAppMessage
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.StringResourceHolder
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.actions.AbstractGlobalAppMessage
import chat.schildi.revenge.actions.GlobalAppMessage
import chat.schildi.revenge.actions.platformGlobalContext
import chat.schildi.revenge.config.ConfigWatchers
import chat.schildi.revenge.model.DraftRepo
import chat.schildi.revenge.model.LoadCheckPoint
import chat.schildi.revenge.model.LoadStateHolder
import chat.schildi.revenge.model.RevengeRoomListDataSource
import chat.schildi.revenge.model.verification.ScIncomingVerificationRequest
import chat.schildi.revenge.model.asCheckpointLoadedOrPending
import chat.schildi.revenge.store.AppStateStore
import chat.schildi.revenge.util.throttleLatest
import co.touchlab.kermit.Logger
import dev.zacsweers.metro.createGraphFactory
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.x.di.AppGraph
import kotlinx.collections.immutable.persistentHashMapOf
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentHashMap
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.combineTransform
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import shire.res.generated.resources.Res
import shire.res.generated.resources.toast_key_config_reload_error
import shire.res.generated.resources.toast_key_config_reload_success
import java.util.Locale
import kotlin.collections.map
import kotlin.concurrent.atomics.AtomicBoolean
import kotlin.concurrent.atomics.ExperimentalAtomicApi
import kotlin.system.exitProcess

val GlobalActionsScope = ScCoroutines.scope(Dispatchers.IO, "GlobalActionScope")

private const val MESSAGE_ID_KEY_CONFIG = "keyConfig"

// For KeyboardActionHandler via headless IPC
const val HEADLESS_WINDOW_ID = -1

// Allow accessing this one outside of UI state, so we don't need  full UI state for push notifications.
val RevengeAppGraph = createGraphFactory<AppGraph.Factory>().create()

@OptIn(ExperimentalAtomicApi::class)
object UiState {
    private val log = Logger.withTag("UiState")
    private val scope = ScCoroutines.scope(Dispatchers.IO, "UiState")
    private val shutdownScope = CoroutineScope(Dispatchers.Default)
    private val isShuttingDown = AtomicBoolean(false)
    @Suppress("ConstantLocale")
    private val initialLocale = Locale.getDefault()

    val appGraph: AppGraph = RevengeAppGraph

    private var exitApplication: (() -> Unit)? = null
    var headlessKeyboardActionHandler: KeyboardActionHandler? = null
        private set

    private val _initialClientRestoreComplete = MutableStateFlow(false)
    val initialClientRestoreComplete = _initialClientRestoreComplete.asStateFlow()
    val minimizedToTray = platformWindowManager.minimizedToTray

    private val _forceRecreationCounter = MutableStateFlow(0)
    val forceRecreationCounter = _forceRecreationCounter.asStateFlow()
    private val _trayIconRecreationCounter = MutableStateFlow(0)
    val trayIconRecreationCounter = _trayIconRecreationCounter.asStateFlow()

    private val _globalMessageBoard = MutableStateFlow<Map<String, AbstractGlobalAppMessage>>(emptyMap())
    val globalMessageBoard = _globalMessageBoard.asStateFlow()

    val globalLoadState = LoadStateHolder()

    private val closeToTray = RevengePrefs
        .settingFlow(ScPrefs.CLOSE_TO_TRAY)
        .stateIn(
            scope,
            SharingStarted.Eagerly,
            RevengePrefs.getCachedOrDefaultValue(ScPrefs.CLOSE_TO_TRAY),
        )

    private val vsyncEnabled = RevengePrefs
        .settingFlow(ScPrefs.SKIKO_VSYNC)
        .distinctUntilChanged()
        .onEach {
            log.d { "Setting vsync=$it" }
            System.setProperty("skiko.vsync.enabled", it.toString())
        }
        .stateIn(scope, SharingStarted.Eagerly, null)

    private val clientCreationSettings = RevengePrefs.clientCreationSettingsFlow().throttleLatest(10_000)

    val hasInboxOpen = platformWindowManager.windows.flatMerge(
        map = {
            it.destinationHolder.state
        },
        merge = {
            it.any { it.destination.category == DestinationCategory.INBOX }
        },
        onEmpty = { false },
    ).stateIn(scope, SharingStarted.Eagerly, false)

    private val keybindingsConfigWatcher = ConfigWatchers.keybindings(
        scope,
        readDefaultFallback = {
            Res.readBytes("files/keybindings-default.toml").decodeToString()
        },
        onReloadSuccess = {
            publishGlobalAppMessage(
                GlobalAppMessage(
                    message = Res.string.toast_key_config_reload_success.toStringHolder(),
                    uniqueId = MESSAGE_ID_KEY_CONFIG,
                )
            )
        },
        onError = { error ->
            publishGlobalAppMessage(
                GlobalAppMessage(
                    message = StringResourceHolder(
                        Res.string.toast_key_config_reload_error,
                        (error?.message ?: "Unknown").toStringHolder()
                    ),
                    uniqueId = MESSAGE_ID_KEY_CONFIG,
                    isError = true,
                    autoDismissDuration = null,
                )
            )
        },
    )
    val keybindingsConfig = keybindingsConfigWatcher.config

    // Allow temporarily disabling sessions on clear cache, in order to rebuild the client afterward.
    private val disabledSessions = MutableStateFlow(emptySet<SessionId>())
    private val _failedSessions = MutableStateFlow(emptyMap<SessionId, Throwable>())
    val failedSessions = _failedSessions.asStateFlow()

    val knownSessionIds: Flow<List<SessionId>> = appGraph.sessionStore.sessionsFlow().map {
        it.map { SessionId(it.userId) }
    }.distinctUntilChanged()

    val matrixClients = combineTransform(
        disabledSessions,
        appGraph.sessionStore.sessionsFlow(),
        clientCreationSettings,
    ) { disabled, allSessions, settings ->
        val persistedSessions = allSessions.filter { SessionId(it.userId) !in disabled }
        globalLoadState.addExpected(
            *persistedSessions.map { LoadCheckPoint.Client(SessionId(it.userId)) }.toTypedArray()
        )
        val startTs = System.currentTimeMillis()
        log.i("Restoring ${persistedSessions.size} sessions; client creation settings: $settings")
        val sessions = appGraph.sessionCache.runBatchRestore {
            if (StaticRevengeSdkConfig.clientCreationSettings != settings) {
                val clients = appGraph.sessionCache.matrixClients.value
                emit(persistentHashMapOf())
                withContext(NonCancellable) {
                    appGraph.sessionCache.removeAll()
                    shutdownClients(clients)
                    StaticRevengeSdkConfig.applyClientCreationSettings(settings)
                }
            }
            val sessionJobs = persistedSessions.map { sessionData ->
                scope.async {
                    val sessionId = SessionId(sessionData.userId)
                    log.i("Restoring session for $sessionId")
                    getOrRestoreInBatch(sessionId)
                        .onFailure { e ->
                            log.e("Failed to restore session for $sessionId", e)
                            _failedSessions.update { it + (sessionId to e) }
                        }
                        .onSuccess {
                            _failedSessions.update { it - sessionId }
                        }
                        .also {
                            globalLoadState.handleResult(LoadCheckPoint.Client(sessionId), it)
                        }
                        .getOrNull()
                }
            }
            sessionJobs.mapNotNull { it.await() }
        }
        val finishedTs = System.currentTimeMillis()
        log.i("${sessions.size} sessions restored in ${finishedTs - startTs} ms")

        if (!initialClientRestoreComplete.value) {
            val destination = if (sessions.isEmpty()) {
                Destination.AccountManagement(isInitialSetup = true)
            } else {
                Destination.Inbox
            }
            clearSplashScreen(destination)
            _initialClientRestoreComplete.value = true
        }
        emit(sessions.associateBy { it.sessionId }.toPersistentHashMap())
    }.stateIn(scope, SharingStarted.Eagerly, persistentHashMapOf())

    val combinedSessions: CombinedSessions = matrixClients.map {
        it.values.map {
            LoadedSession(it, appGraph.sessionGraphFactory.create(it))
        }
    }.stateIn(scope, SharingStarted.Eagerly, persistentListOf())

    val currentValidSessionIds = combinedSessions.map { it.map { it.client.sessionId.value } }
        .stateIn(scope, SharingStarted.Eagerly, null)

    val ownProfiles = matrixClients.map { it.values.toList() }.flatMerge(
        map = { it.userProfile },
        onEmpty = { emptyMap() },
        merge = { it.associateBy { it.userId } },
    )
    val disambiguatedSessionNames = combine(knownSessionIds, ownProfiles) { sessionIds, profiles ->
        val allUserNames = profiles.values.mapNotNull { it.displayName }
        val allLocalParts = sessionIds.map { it.extractedDisplayName }
        val allServerNames = sessionIds.mapNotNull { it.domainName }
        sessionIds.associateWith { sessionId ->
            val displayName = profiles[sessionId]?.displayName
            if (!displayName.isNullOrBlank() && allUserNames.count { it == displayName } == 1) {
                return@associateWith displayName
            }
            val localPart = sessionId.extractedDisplayName
            if (localPart !in allUserNames && allLocalParts.count { it == localPart } == 1) {
                return@associateWith localPart
            }
            val serverName = sessionId.domainName ?: return@associateWith sessionId.value
            if (allServerNames.count { it == serverName } == 1) {
                return@associateWith serverName
            }
            return@associateWith sessionId.value
        }
    }.stateIn(scope, SharingStarted.WhileSubscribed(1000), null)

    val appStateStore = AppStateStore(scope)
    val sessionIdComparator = appStateStore.sessionIdComparator
    val sessionIdOrder = appStateStore.sessionIdOrder

    private val _mutedAccounts = MutableStateFlow<Set<SessionId>?>(null)
    val mutedAccounts = _mutedAccounts.asStateFlow()

    val currentLocale = RevengePrefs.settingFlow(ScPrefs.LOCALE).onEach {
        val localeToSet = when (it) {
            "" -> initialLocale
            else -> Locale.forLanguageTag(it)
        }
        if (localeToSet != Locale.getDefault()) {
            Locale.setDefault(localeToSet)
        }
    }.stateIn(scope, SharingStarted.Eagerly, "")

    init {
        scope.launch {
            // Kick initial session load
            appGraph.sessionStore.getAllSessions()
        }

        // Restore muted accounts state. After restore, start persisting stuff.
        scope.launch {
            val restoredMutedAccounts = appStateStore.config.filterNotNull().first().mutedAccounts
            log.d { "Restoring ${restoredMutedAccounts.size} muted accounts" }
            _mutedAccounts.update {
                if (it == null) {
                    restoredMutedAccounts.map { SessionId(it) }.toSet()
                } else {
                    log.w { "Race condition restoring muted accounts" }
                    it
                }
            }

            // Ensure all accounts tracked in app state sort order
            combine(
                appStateStore.config,
                currentValidSessionIds,
            ) { currentAccountMeta, sessionIds ->
                currentAccountMeta ?: return@combine
                sessionIds ?: return@combine
                if (sessionIds.any { it !in currentAccountMeta.sortedAccounts }) {
                    // Fill in missing accounts, so we get a deterministic order and user has it easier to modify manually
                    appStateStore.ensureAllSessionIdsTracked(sessionIds)
                }
            }.launchIn(scope)

            // Persist muted account setting
            mutedAccounts.throttleLatest(1000).onEach {
                appStateStore.persistMutedAccounts(it.orEmpty().map(SessionId::value))
            }.launchIn(scope)
        }

        // Global room list needs just one observing scope for notification settings
        RevengeRoomListDataSource.observeInvalidationSignals(scope)
    }

    fun initializeWith(exitApplication: () -> Unit, startInTray: Boolean) {
        if (this.exitApplication != null || this.headlessKeyboardActionHandler != null) {
            throw IllegalStateException("Initializing UiState twice")
        }

        // Initialize the desktop lifecycle callback and headless keyboard handler
        this.exitApplication = exitApplication
        headlessKeyboardActionHandler = KeyboardActionHandler(
            platformGlobalContext,
            GlobalActionsScope,
            HEADLESS_WINDOW_ID,
            null,
        ) {
            false
        }
        platformWindowManager.setMinimized(startInTray)

        // Block until vsync is set up, since we need to set it before opening windows
        val initialVsync = runBlocking {
            vsyncEnabled.first { it != null }
        }
        log.i { "Starting with vsync=$initialVsync" }
    }

    fun setAccountMuted(sessionId: SessionId, muted: Boolean) {
        _mutedAccounts.update {
            if (muted) {
                it.orEmpty() + sessionId
            } else {
                it.orEmpty() - sessionId
            }
        }
    }

    fun toggleAccountMuted(sessionId: SessionId) {
        _mutedAccounts.update {
            if (it == null) {
                setOf(sessionId)
            } else if (sessionId in it) {
                it - sessionId
            } else {
                it + sessionId
            }
        }
    }

    fun selectClient(
        sessionId: SessionId,
        scope: CoroutineScope,
        loadStateHolder: LoadStateHolder? = null,
    ) = matrixClients.map {
        val client = it[sessionId]
        loadStateHolder?.set(
            LoadCheckPoint.Client(sessionId),
            client.asCheckpointLoadedOrPending(),
        )
        client
    }.stateIn(scope, SharingStarted.Eagerly, null)

    fun currentClientFor(sessionId: SessionId) = matrixClients.value[sessionId]

    private fun clearSplashScreen(destination: Destination) {
        platformWindowManager.windows.value.forEach { window ->
            if (window.destinationHolder.state.value.destination is Destination.Splash) {
                window.destinationHolder.navigate(destination, NavigationPreference.REPLACE)
            }
        }
    }

    fun openWindow(
        destination: Destination,
        preferNewTask: Boolean,
        initialTitle: ComposableStringHolder? = null,
    ) {
        platformWindowManager.openWindow(destination, preferNewTask, initialTitle)
    }

    fun closeWindow(windowId: WindowId, closeUnlessLast: Boolean = false): Boolean {
        return platformWindowManager.closeWindow(
            windowId = windowId,
            closeUnlessLast = closeUnlessLast,
        ) {
            if (closeToTray.value) {
                setMinimized(true)
            } else {
                exit()
            }
        }
    }

    fun exit() {
        if (isShuttingDown.compareAndSet(false, true)) {
            shutdownScope.launch {
                log.i("Shutting down coroutines")
                ScCoroutines.shutdown()
                log.i("Shutting down clients")
                shutdownClients()
                log.i("Shutting down application")
                exitApplication?.let {
                    withContext(Dispatchers.Main) { it() }
                } ?: run {
                    log.e("Compose application not tracked for shutdown")
                }
                log.i("Waiting for coroutines to finish")
                if (!ScCoroutines.awaitShutdownFinished(30_000L)) {
                    log.w("Timed out waiting for coroutines to finish")
                }
                DraftRepo.stopAndFlush()
                log.i("Shutdown finished")
                exitProcess(0)
            }
        }
    }

    fun recreateUi() {
        _forceRecreationCounter.update { it + 1 }
        _trayIconRecreationCounter.update { it + 1 }
    }

    fun recreateTayIcon() {
        scope.launch {
            delay(1000)
            _trayIconRecreationCounter.update { it + 1 }
        }
    }

    fun recreateWindow(windowId: Int) {
        platformWindowManager.recreateWindow(scope, windowId)
    }

    fun setMinimized(minimized: Boolean) = platformWindowManager.setMinimized(minimized)

    fun disableSession(sessionId: SessionId) {
        disabledSessions.update { it + sessionId }
        appGraph.sessionCache.remove(sessionId)
    }

    private suspend fun shutdownClients() {
        val clients = matrixClients.value.values
        disabledSessions.update { it + currentValidSessionIds.value?.map(::SessionId).orEmpty() }
        appGraph.sessionCache.removeAll()
        shutdownClients(clients)
    }

    private suspend fun shutdownClients(clients: Collection<MatrixClient>) {
        clients.forEach { client ->
            try {
                client.shutdownClient()
            } catch (e: Exception) {
                log.e("Failed to shutdown client ${client.sessionId}", e)
            }
        }
    }

    fun enableSession(sessionId: SessionId) {
        disabledSessions.update { it - sessionId }
    }

    fun postIncomingVerificationRequest(request: ScIncomingVerificationRequest) {
        publishGlobalAppMessage(VerificationRequestAppMessage(request))
    }

    private fun publishGlobalAppMessage(message: AbstractGlobalAppMessage) {
        _globalMessageBoard.update {
            it + (message.globalId to message)
        }
    }

    fun dismissGlobalAppMessage(message: AbstractGlobalAppMessage) {
        _globalMessageBoard.update {
            it.filter { it.value != message }
        }
    }

    fun dismissGlobalAppMessage(globalMessageId: String) {
        _globalMessageBoard.update {
            it - globalMessageId
        }
    }
}
