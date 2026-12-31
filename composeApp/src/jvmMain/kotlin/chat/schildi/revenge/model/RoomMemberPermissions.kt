package chat.schildi.revenge.model

import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.core.UserId
import io.element.android.libraries.matrix.api.room.BaseRoom
import io.element.android.libraries.matrix.api.room.JoinedRoom
import io.element.android.libraries.matrix.api.room.RoomMember
import io.element.android.libraries.matrix.api.room.powerlevels.permissionsFlow
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map

data class RoomMemberPermissions(
    val ownPowerLevel: Long,
    val canInvite: Boolean,
    val canKick: Boolean,
    val canBan: Boolean,
)

@OptIn(ExperimentalCoroutinesApi::class)
fun roomMemberPermissionsFlow(
    sessionId: SessionId,
    room: Flow<BaseRoom?>,
    roomMembersById: Flow<Map<UserId, RoomMember>?>,
): Flow<RoomMemberPermissions?> = combine(
    room,
    roomMembersById.map { it?.get(sessionId)?.powerLevel }.distinctUntilChanged(),
) { room, ownPowerLevel ->
    Pair(room as? JoinedRoom, ownPowerLevel)
}.flatMapLatest { [room, ownPowerLevel] ->
    ownPowerLevel ?: return@flatMapLatest flowOf(null)
    room?.permissionsFlow(null) {
        RoomMemberPermissions(
            ownPowerLevel = ownPowerLevel,
            canInvite = it.canOwnUserInvite(),
            canKick = it.canOwnUserKick(),
            canBan = it.canOwnUserBan(),
        )
    } ?: flowOf(null)
}
