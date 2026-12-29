package chat.schildi.revenge.model.account

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import chat.schildi.revenge.Destination
import chat.schildi.revenge.DestinationStateHolder
import chat.schildi.revenge.UiState
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.flatMergeCombinedWith
import chat.schildi.revenge.model.verification.RevengeDeviceVerificationProvider
import chat.schildi.revenge.model.verification.ScOutgoingVerificationRequest
import co.touchlab.kermit.Logger
import io.element.android.libraries.matrix.api.auth.OAuthPrompt
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.encryption.BackupState
import io.element.android.libraries.matrix.api.encryption.RecoveryState
import io.element.android.libraries.matrix.api.verification.SessionVerifiedStatus
import io.element.android.libraries.matrix.api.verification.VerificationRequest
import io.element.android.libraries.sessionstorage.api.SessionData
import io.element.android.x.di.AppGraph
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class AccountManagementData(
    val session: SessionData,
    val sessionVerifiedStatus: SessionVerifiedStatus? = null,
    val backupState: BackupState? = null,
    val recoveryState: RecoveryState? = null,
    val isMuted: Boolean = false,
) {
    val needsVerification: Boolean
        get() = sessionVerifiedStatus == SessionVerifiedStatus.NotVerified
    val sessionId: SessionId
        get() = SessionId(session.userId)
}

enum class LoginVariant {
    PASSWORD,
    OAUTH,
}

class AccountManagementViewModel(
    appGraph: AppGraph = UiState.appGraph,
    private val oAuthRepo: OAuthRepo = RevengeOAUthRepo,
) : ViewModel() {
    private val sessionStore = appGraph.sessionStore
    private val authService = appGraph.authenticationService
    private val sessionCache = appGraph.sessionCache

    private val log = Logger.withTag("AccountManagement")

    private val sessions = sessionStore.sessionsFlow()

    private val sessionIdComparator = UiState.sessionIdComparator

    val oauthState = oAuthRepo.state

    val accounts = sessions.flatMergeCombinedWith(
        map = { session, _ ->
            val client = sessionCache.getOrRestore(SessionId(session.userId)).getOrNull()
                ?: return@flatMergeCombinedWith flowOf(AccountManagementData(session))
            combine(
                client.sessionVerificationService.sessionVerifiedStatus,
                client.encryptionService.backupStateStateFlow,
                client.encryptionService.recoveryStateStateFlow,
            ) { sessionVerifiedStatus, backupState, recoveryState ->
                AccountManagementData(
                    session = session,
                    sessionVerifiedStatus = sessionVerifiedStatus,
                    backupState = backupState,
                    recoveryState = recoveryState,
                )
            }
        },
        merge = { accounts, [comparator, mutedAccounts] ->
            accounts
                .map {
                    val muted = it.sessionId in mutedAccounts.orEmpty()
                    if (muted != it.isMuted) {
                        it.copy(isMuted = muted)
                    } else {
                        it
                    }
                }
                .sortedWith(AccountComparator(comparator) {
                    SessionId(it.session.userId)
                })
                .toPersistentList()
        },
        onEmpty = { persistentListOf() },
        other = combine(sessionIdComparator, UiState.mutedAccounts) { a, b -> a to b },
    ).stateIn(
        viewModelScope,
        SharingStarted.Eagerly,
        persistentListOf()
    )

    suspend fun setHomeserver(homeserver: String) =
        authService.setHomeserver(normalizeHomeserver(homeserver))
            .onSuccess { log.d { "Set homeserver to $homeserver" } }
            .onFailure { log.w("Failed to set homeserver to $homeserver", it) }

    private fun normalizeHomeserver(homeserver: String): String =
        homeserver.trim().let {
            if (it.contains("://")) it else "https://$it"
        }

    suspend fun loginWithPassword(username: String, password: String): Result<SessionId> =
        authService.login(username, password)
            .onSuccess { log.i { "Logged in to $username" } }
            .onFailure { log.w("Failed to log in to $username", it) }

    suspend fun loginWithBrowser(actionContext: ActionContext): Result<Unit> {
        return runCatching {
            val oauthDetails = authService.getOAuthUrl(
                prompt = OAuthPrompt.Login,
                loginHint = null,
            ).getOrThrow()
            oAuthRepo.onOAuthRequestLaunched(oauthDetails)
            when (val result = actionContext.openLink(oauthDetails.url)) {
                is ActionResult.Success -> Unit
                is ActionResult.Failure -> error(result.message)
                else -> error("Unexpected result trying to open browser: $result")
            }
        }.onSuccess {
            log.i { "Opened browser login" }
        }.onFailure { failure ->
            log.w("Failed to log in with browser", failure)
            oAuthRepo.onOAuthRequestFailed(failure)
        }
    }

    suspend fun verify(session: SessionData, recoveryKey: String): Result<Unit> {
        return sessionCache.getOrRestore(SessionId(session.userId))
            .getOrElse { return Result.failure(it) }
            .encryptionService
            .recover(recoveryKey)
            .onSuccess { log.i { "Verified ${session.userId}" } }
            .onFailure { log.w("Failed to verify ${session.userId}", it) }
    }

    fun launchDeviceVerification(
        sessionId: SessionId,
        destinationStateHolder: DestinationStateHolder,
    ): Result<Unit> {
        val client = UiState.currentClientFor(sessionId) ?: return Result.failure(IllegalStateException("Client not ready"))
        viewModelScope.launch {
            client.sessionVerificationService.requestDeviceVerification()
            RevengeDeviceVerificationProvider.setActiveRequest(
                ScOutgoingVerificationRequest(
                    sessionId = sessionId,
                    ts = System.currentTimeMillis(),
                    request = VerificationRequest.Outgoing.CurrentSession,
                )
            )
            destinationStateHolder.navigate(Destination.VerificationRequest(sessionId))
        }
        return Result.success(Unit)
    }
}
