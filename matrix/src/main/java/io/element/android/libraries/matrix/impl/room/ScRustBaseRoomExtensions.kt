package io.element.android.libraries.matrix.impl.room

import io.element.android.libraries.matrix.impl.util.mxCallbackFlow
import kotlinx.coroutines.flow.conflate
import org.matrix.rustcomponents.sdk.RoomMembersUpdatesListener

internal fun RustBaseRoom.baseRoomMemberUpdates() = mxCallbackFlow<Unit> {
    innerRoom.subscribeToMembersUpdates(object : RoomMembersUpdatesListener {
        override fun onUpdate() {
            trySend(Unit)
        }
    })
}.conflate()
