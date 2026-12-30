package chat.schildi.revenge.model

import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomAlias
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.RoomIdOrAlias
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.core.toRoomIdOrAlias
import io.element.android.libraries.matrix.api.room.BaseRoom
import io.element.android.libraries.matrix.api.room.JoinedRoom
import io.element.android.libraries.matrix.api.room.StartDMResult
import io.element.android.libraries.matrix.api.room.startDM
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update

sealed interface PendingActionState {
    sealed interface Pending : PendingActionState
    data object InProgress : Pending
    data object AwaitingServerEcho : Pending
}

sealed interface PendingAction {
    val requiresEcho: Boolean
    fun conflictingActions(): Set<PendingAction> = emptySet()
    sealed interface JoinableRoomAction {
        val sessionId: SessionId
        val roomId: RoomId
    }
    data class RoomJoin(override val sessionId: SessionId, override val roomId: RoomId) : PendingAction, JoinableRoomAction {
        override val requiresEcho = true
        override fun conflictingActions() = setOf(RoomLeave(sessionId, roomId))
    }
    data class RoomLeave(override val sessionId: SessionId, override val roomId: RoomId) : PendingAction, JoinableRoomAction {
        override val requiresEcho = false
        override fun conflictingActions() = setOf(RoomJoin(sessionId, roomId))
    }
    data class DmStart(val sessionId: SessionId, val userId: UserId) : PendingAction {
        override val requiresEcho = false
    }
    data class UserInvite(val sessionId: SessionId, val roomId: RoomId, val userId: UserId) : PendingAction {
        override val requiresEcho = false
    }
}

object PendingGlobalActions {
    private val pending = MutableStateFlow(emptyMap<PendingAction, PendingActionState>())

    fun onActionLaunched(action: PendingAction) {
        pending.update { it + (action to PendingActionState.InProgress) }
    }

    fun onActionEcho(action: PendingAction) {
        pending.update { it - action }
    }

    fun onResult(action: PendingAction, success: Boolean) {
        pending.update {
            when {
                success && action.requiresEcho -> it + (action to PendingActionState.AwaitingServerEcho)
                else -> it - action
            }
        }
    }

    fun follow(action: PendingAction) = pending.map { it[action] }
    fun <T>map(transform: (get: (PendingAction) -> PendingActionState?) -> T) = pending.map { transform(it::get) }

    inline fun <T>withActionTracked(action: PendingAction, block: () -> Result<T>): Result<T> {
        var success = false
        return try {
            onActionLaunched(action)
            block().also {
                success = it.isSuccess
            }
        } finally {
            onResult(action, success)
        }
    }
}

suspend fun MatrixClient.joinRoomTracked(roomId: RoomId) = PendingGlobalActions.withActionTracked(PendingAction.RoomJoin(sessionId, roomId)) {
    joinRoom(roomId)
}

suspend fun MatrixClient.joinRoomByIdAndAliasTracked(
    roomId: RoomId,
    roomIdOrAlias: RoomIdOrAlias,
    serverNames: List<String>,
) = PendingGlobalActions.withActionTracked(PendingAction.RoomJoin(sessionId, roomId)) {
    joinRoomByIdOrAlias(roomIdOrAlias, serverNames)
}

suspend fun MatrixClient.joinRoomByIdOrAliasTracked(
    roomIdOrAlias: RoomIdOrAlias,
    serverNames: List<String>,
) = when (roomIdOrAlias) {
    // Alias tracking not supported without roomId
    is RoomIdOrAlias.Alias -> joinRoomByIdOrAlias(roomIdOrAlias, serverNames)
    is RoomIdOrAlias.Id -> PendingGlobalActions.withActionTracked(PendingAction.RoomJoin(sessionId, roomIdOrAlias.roomId)) {
        joinRoomByIdOrAlias(roomIdOrAlias, serverNames)
    }
}

suspend fun MatrixClient.startDmTracked(userId: UserId) = PendingGlobalActions.withActionTracked(PendingAction.DmStart(sessionId, userId)) {
    when (val result = startDM(userId, createIfDmDoesNotExist = true, isEncryped = true)) {
        is StartDMResult.Success -> Result.success(result.roomId)
        is StartDMResult.Failure -> Result.failure(result.throwable)
        StartDMResult.DmDoesNotExist -> Result.failure(IllegalStateException("DM does not exist"))
    }
}

suspend fun BaseRoom.joinTracked() = PendingGlobalActions.withActionTracked(PendingAction.RoomJoin(sessionId, roomId)) {
    join()
}

suspend fun BaseRoom.leaveTracked() = PendingGlobalActions.withActionTracked(PendingAction.RoomLeave(sessionId, roomId)) {
    leave()
}

suspend fun JoinedRoom.inviteUserTracked(userId: UserId) = PendingGlobalActions.withActionTracked(PendingAction.UserInvite(sessionId, roomId, userId)) {
    inviteUserById(userId)
}
