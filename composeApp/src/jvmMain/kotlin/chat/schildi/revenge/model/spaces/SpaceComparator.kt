package chat.schildi.revenge.model.spaces

import chat.schildi.revenge.model.ScopedRoomSummary
import io.element.android.libraries.matrix.api.core.SessionId

class SpaceComparator(
    private val sessionIdComparator: Comparator<SessionId> = compareBy { it.value },
) : Comparator<SpaceListDataSource.AbstractSpaceHierarchyItem> {
    val scopedRoomOrderFallback = compareBy<ScopedRoomSummary, SessionId>(sessionIdComparator) { it.sessionId }
        .thenBy { it.summary.info.name?.lowercase() }
        .thenBy { it.summary.roomId.value }

    override fun compare(left: SpaceListDataSource.AbstractSpaceHierarchyItem, right: SpaceListDataSource.AbstractSpaceHierarchyItem): Int {
        val byOrder = nullsLast<String>().compare(left.order.order, right.order.order)
        return if (byOrder == 0) {
            when (left) {
                is SpaceListDataSource.SpaceHierarchyItem if right is SpaceListDataSource.SpaceHierarchyItem -> {
                    scopedRoomOrderFallback.compare(left.room, right.room)
                }

                is SpaceListDataSource.SessionIdPseudoSpaceItem if right is SpaceListDataSource.SessionIdPseudoSpaceItem -> {
                    // Account pseudo spaces are grouped together but ordered by account order between each other
                    sessionIdComparator.compare(left.sessionId, right.sessionId)
                }

                is SpaceListDataSource.SpaceHierarchyItem -> {
                    // Pseudo spaces before real spaces
                    1
                }

                else -> {
                    if (right is SpaceListDataSource.SpaceHierarchyItem) {
                        // Pseudo spaces before real spaces
                        -1
                    } else {
                        // Maintain original order
                        0
                    }
                }
            }
        } else {
            byOrder
        }
    }
}
