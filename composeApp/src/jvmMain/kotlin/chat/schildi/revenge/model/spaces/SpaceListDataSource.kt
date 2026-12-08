package chat.schildi.revenge.model.spaces

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.material.icons.filled.ChatBubble
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.MeetingRoom
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.RemoveRedEye
import androidx.compose.material.icons.filled.Rocket
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Tag
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.graphics.vector.ImageVector
import chat.schildi.lib.preferences.ScPref
import chat.schildi.matrixsdk.ROOM_ACCOUNT_DATA_SPACE_ORDER
import chat.schildi.matrixsdk.SpaceOrderSerializer
import chat.schildi.revenge.preferences.RevengePrefs
import chat.schildi.lib.preferences.ScPreferencesStore
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.lib.preferences.safeLookup
import chat.schildi.revenge.CombinedSessions
import chat.schildi.revenge.ScCoroutines
import chat.schildi.revenge.UiState
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.resources.HardcodedStringHolder
import chat.schildi.resources.StringResourceHolder
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.flatMerge
import chat.schildi.revenge.flatMergeCombinedWith
import chat.schildi.revenge.model.ScopedRoomKey
import chat.schildi.revenge.model.ScopedRoomSummary
import chat.schildi.revenge.model.account.AccountComparator
import co.touchlab.kermit.Logger
import dev.zacsweers.metro.Inject
import io.element.android.libraries.matrix.api.MatrixClient
import io.element.android.libraries.matrix.api.core.RoomId
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.room.MatrixSpaceChildInfo
import io.element.android.libraries.matrix.api.roomlist.RoomSummary
import io.element.android.libraries.matrix.api.user.MatrixUser
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableSet
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toImmutableList
import kotlinx.collections.immutable.toImmutableSet
import kotlinx.collections.immutable.toPersistentHashMap
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.shareIn
import shire.res.generated.resources.Res
import shire.res.generated.resources.nameless_space_fallback_title
import shire.res.generated.resources.pseudo_space_dms
import shire.res.generated.resources.pseudo_space_favorites
import shire.res.generated.resources.pseudo_space_groups
import shire.res.generated.resources.pseudo_space_invites
import shire.res.generated.resources.pseudo_space_notifications_short
import shire.res.generated.resources.pseudo_space_spaceless_groups_short
import shire.res.generated.resources.pseudo_space_spaceless_short
import shire.res.generated.resources.pseudo_space_unread
import shire.res.generated.resources.pref_space_all_rooms_title
import shire.res.generated.resources.pseudo_space_joined
import timber.log.Timber

const val REAL_SPACE_ID_PREFIX = "s:"
const val PSEUDO_SPACE_ID_PREFIX = "p:"

const val PSEUDO_SPACE_ID_NO_FILTER = "*"

private typealias ScopedSpaceId = ScopedRoomKey

data class SpaceBuilderRoom(
    val client: MatrixClient,
    val summary: RoomSummary,
) {
    val id: ScopedSpaceId
        get() = ScopedSpaceId(client.sessionId, summary.roomId)
    fun toScopedRoomSummary() = ScopedRoomSummary(
        client.sessionId,
        summary,
        latestEventMessageMetadata = null, // We're not going to render message previews for spaces
    )
}

data class SpaceOrphanCatcher(
    val excludedRooms: ImmutableSet<String>,
    val instances: ImmutableList<PerSession>,
) {
    data class PerSession(
        val sessionId: SessionId,
        val filterIsDirect: Boolean?,
        val filterIsInvite: Boolean?,
    )
}

sealed interface SpaceOrder {
    val order: String?
    val canEdit: Boolean
    data class AccountData(
        override val order: String?,
        val sessionId: SessionId,
    ) : SpaceOrder {
        override val canEdit = true
    }
    data class SpaceChild(
        override val order: String?,
        val parentSpaceId: RoomId,
        override val canEdit: Boolean,
    ) : SpaceOrder
    data class ScPrefs(
        override val order: String?,
        val pref: ScPref<String>,
    ) : SpaceOrder {
        override val canEdit = true
    }
}

val RevengeSpaceListDataSource = SpaceListDataSource()

@Inject
class SpaceListDataSource(
    private val combinedSessions: CombinedSessions = UiState.combinedSessions,
    private val scPreferencesStore: ScPreferencesStore = RevengePrefs,
    private val sessionIdComparatorFlow: Flow<Comparator<SessionId>> = UiState.sessionIdComparator,
) {
    private val log = Logger.withTag("SpaceListDataSource")
    private val scope = ScCoroutines.scope(Dispatchers.Default, "SpaceListDataSource")

    private val spaceComparatorFlow = sessionIdComparatorFlow.map { SpaceComparator(it) }

    private val _forceRebuildFlow = MutableStateFlow(System.currentTimeMillis())

    val allSpacesFlat = combinedSessions.flatMerge(
        map = { input ->
            input.client.roomListService.allSpaces.summaries.map {
                it.map {
                    SpaceBuilderRoom(input.client, it)
                }
            }
        },
        merge = {
            // No need to do sophisticated sorted merging at this time, before we built any hierarchy
            it.asIterable().flatten()
        },
        onEmpty = { emptyList() },
    ).flowOn(Dispatchers.Default)

    val spaceSummariesByKey = allSpacesFlat.map {
        it.associate { it.id to it.summary }.toPersistentHashMap()
    }

    private val accounts = combinedSessions.flatMergeCombinedWith(
        map = { session, _ ->
            session.client.userProfile
        },
        merge = { accounts, comparator ->
            accounts.sortedWith(AccountComparator(comparator) { it.userId })
        },
        onEmpty = { emptyList() },
        other = sessionIdComparatorFlow,
    )

    private val fixedPseudoSpaceIdSuggestions = listOf(
        JoinedPseudoSpaceItem.ID,
        FavoritesPseudoSpaceItem.ID,
        DmsPseudoSpaceItem.ID,
        GroupsPseudoSpaceItem.ID,
        SpacelessGroupsPseudoSpaceItem.ID,
        SpacelessPseudoSpaceItem.ID,
        NotificationsPseudoSpaceItem.ID,
        UnreadPseudoSpaceItem.ID,
        InvitePseudoSpaceItem.ID,
    )

    val pseudoSpaceIdSuggestions = accounts.map { accounts ->
        fixedPseudoSpaceIdSuggestions + accounts.map { SessionIdPseudoSpaceItem.idFor(it.userId) }
    }

    fun isValidPseudoSpaceId(id: String) =
        fixedPseudoSpaceIdSuggestions.contains(id) || id.startsWith(SessionIdPseudoSpaceItem.ID_PREFIX)

    val allSpacesHierarchical = combine(
        accounts,
        allSpacesFlat,
        scPreferencesStore.pseudoSpaceSettingsFlow(),
        spaceComparatorFlow,
        _forceRebuildFlow,
    ) { accounts, flatSpaces, settings, spaceComparator, _ ->
        Timber.d("Rebuilding space hierarchy for ${flatSpaces.size} spaces")
        buildSpaceHierarchy(accounts, flatSpaces, settings, spaceComparator)
    }.flowOn(Dispatchers.Default)
        .shareIn(
            scope = scope,
            started = SharingStarted.WhileSubscribed(
                stopTimeoutMillis = 5_000,
                replayExpirationMillis = Long.MAX_VALUE,
            ),
            replay = 1,
        )

    private suspend fun buildSpaceHierarchy(
        accounts: List<MatrixUser>,
        spaceSummaries: List<SpaceBuilderRoom>,
        pseudoSpaceSettings: PseudoSpaceSettings,
        spaceComparator: SpaceComparator,
    ): List<AbstractSpaceHierarchyItem> {
        val pseudoSpaces = mutableListOf<PseudoSpaceItem>()
        pseudoSpaces.add(
            JoinedPseudoSpaceItem(
                StringResourceHolder(Res.string.pseudo_space_joined),
                pseudoSpaceSettings.joined.order,
                pseudoSpaceSettings.joined.enabled,
            )
        )
        pseudoSpaces.add(
            FavoritesPseudoSpaceItem(
                StringResourceHolder(Res.string.pseudo_space_favorites),
                pseudoSpaceSettings.favorites.order,
                pseudoSpaceSettings.favorites.enabled,
            )
        )
        pseudoSpaces.add(
            DmsPseudoSpaceItem(
                StringResourceHolder(Res.string.pseudo_space_dms),
                pseudoSpaceSettings.dms.order,
                pseudoSpaceSettings.dms.enabled,
            )
        )
        pseudoSpaces.add(
            GroupsPseudoSpaceItem(
                StringResourceHolder(Res.string.pseudo_space_groups),
                pseudoSpaceSettings.groups.order,
                pseudoSpaceSettings.groups.enabled,
            )
        )
        val spacedRooms = spaceSummaries.flatMap { it.summary.info.spaceChildren.map { it.roomId } }.toImmutableSet()
        pseudoSpaces.add(
            SpacelessGroupsPseudoSpaceItem(
                StringResourceHolder(Res.string.pseudo_space_spaceless_groups_short),
                pseudoSpaceSettings.spacelessGroups.order,
                pseudoSpaceSettings.spacelessGroups.enabled,
                spacedRooms,
            )
        )
        pseudoSpaces.add(
            SpacelessPseudoSpaceItem(
                StringResourceHolder(Res.string.pseudo_space_spaceless_short),
                pseudoSpaceSettings.spaceless.order,
                pseudoSpaceSettings.spaceless.enabled,
                spacedRooms,
                pseudoSpaceSettings.spacelessGroups.enabled,
            )
        )
        pseudoSpaces.add(
            NotificationsPseudoSpaceItem(
                StringResourceHolder(
                    if (pseudoSpaceSettings.unread.enabled)
                        Res.string.pseudo_space_notifications_short
                    else
                        Res.string.pseudo_space_unread
                ),
                pseudoSpaceSettings.notifications.order,
                pseudoSpaceSettings.notifications.enabled,
                pseudoSpaceSettings.clientUnreadCounts
            )
        )
        pseudoSpaces.add(
            UnreadPseudoSpaceItem(
                StringResourceHolder(Res.string.pseudo_space_unread),
                pseudoSpaceSettings.unread.order,
                pseudoSpaceSettings.unread.enabled,
                pseudoSpaceSettings.clientUnreadCounts
            )
        )
        pseudoSpaces.add(
            InvitePseudoSpaceItem(
                StringResourceHolder(Res.string.pseudo_space_invites),
                pseudoSpaceSettings.invites.order,
                pseudoSpaceSettings.invites.enabled,
            )
        )
        pseudoSpaces.addAll(
            accounts.map {
                SessionIdPseudoSpaceItem(
                    sessionId = it.userId,
                    avatarUrl = it.avatarUrl,
                    order = pseudoSpaceSettings.accounts.order,
                    enabled = pseudoSpaceSettings.accounts.enabled,
                    name = HardcodedStringHolder(it.displayName ?: it.userId.value),
                )
            }
        )
        return (pseudoSpaces + buildSpaceHierarchy(spaceSummaries, spaceComparator, spacedRooms)).sortedWith(spaceComparator)
    }

    // Force rebuilding a space filter. Only a workaround until we can do proper listener to m.space.child state events...
    suspend fun forceRebuildSpaceFilter() {
        _forceRebuildFlow.emit(System.currentTimeMillis())
    }

    /**
     * Build the space hierarchy and avoid loops
     */
    private suspend fun buildSpaceHierarchy(
        spaceSummaries: List<SpaceBuilderRoom>,
        spaceComparator: SpaceComparator,
        spacedRooms: ImmutableSet<String>,
    ): List<AbstractSpaceHierarchyItem> {
        // Map spaceId -> list of child spaces
        val spaceHierarchyMap = HashMap<ScopedSpaceId, MutableList<Pair<MatrixSpaceChildInfo, SpaceBuilderRoom>>>()
        // Map spaceId -> list of regular child rooms
        val regularChildren = HashMap<ScopedSpaceId, MutableList<MatrixSpaceChildInfo>>()
        val rootSpaces = HashSet<SpaceBuilderRoom>(spaceSummaries)
        spaceSummaries.forEach { parentSpace ->
            parentSpace.summary.info.spaceChildren.forEach childLoop@{ spaceChild ->
                val childId = ScopedSpaceId(parentSpace.client.sessionId, RoomId(spaceChild.roomId))
                val child = spaceSummaries.find { it.id == childId }
                if (child == null) {
                    // Treat as regular child, since it doesn't appear to be a space (at least none known to us at this point)
                    regularChildren[parentSpace.id] =
                        regularChildren[parentSpace.id]?.apply { add(spaceChild) } ?: mutableListOf(spaceChild)
                    return@childLoop
                }
                rootSpaces.removeAll { it.summary.roomId.value == spaceChild.roomId }
                spaceHierarchyMap[parentSpace.id] = spaceHierarchyMap[parentSpace.id]?.apply {
                    add(Pair(spaceChild, child))
                } ?: mutableListOf(Pair(spaceChild, child))
            }
        }

        // Build the actual immutable recursive data structures that replicate the hierarchy
        return rootSpaces.map { space ->
            val order = space.client.getRoomAccountData(space.summary.roomId, ROOM_ACCOUNT_DATA_SPACE_ORDER)
                .getOrNull()
                ?.let { SpaceOrderSerializer.deserializeContent(it) }?.getOrNull()?.order
                .let { SpaceOrder.AccountData(it, space.client.sessionId) }
            createSpaceHierarchyItem(
                space,
                order,
                spaceComparator,
                spaceHierarchyMap,
                regularChildren,
                spacedRooms = spacedRooms,
            )
        }.sortedWith(spaceComparator)
    }

    private fun createSpaceHierarchyItem(
        spaceSummary: SpaceBuilderRoom,
        order: SpaceOrder,
        spaceComparator: SpaceComparator,
        hierarchy: HashMap<ScopedSpaceId, MutableList<Pair<MatrixSpaceChildInfo, SpaceBuilderRoom>>>,
        regularChildren: HashMap<ScopedSpaceId, MutableList<MatrixSpaceChildInfo>>,
        forbiddenChildren: List<ScopedSpaceId> = emptyList(),
        spacedRooms: ImmutableSet<String>,
    ): SpaceHierarchyItem {
        // Space children
        val children = hierarchy[spaceSummary.id]?.mapNotNull { (spaceChildInfo, child) ->
            if (child.id in forbiddenChildren) {
                Timber.w("Detected space loop: ${spaceSummary.summary.roomId} -> ${child.summary.roomId.value}")
                null
            } else {
                createSpaceHierarchyItem(
                    child,
                    SpaceOrder.SpaceChild(spaceChildInfo.order, spaceSummary.id.roomId, spaceSummary.summary.info.canUserManageSpaces),
                    spaceComparator,
                    hierarchy,
                    regularChildren,
                    forbiddenChildren + listOf(spaceSummary.id),
                    spacedRooms,
                )
            }
        }?.sortedWith(spaceComparator)?.toImmutableList() ?: persistentListOf()

        // Room children
        val directChildrenRooms = regularChildren[spaceSummary.id].orEmpty().map {
            ScopedRoomKey(spaceSummary.client.sessionId, RoomId(it.roomId))
        }

        val directOrphanCatcher = spaceSummary.summary.info.spaceCatchAll?.takeIf { it.includeOrphans }?.let {
            SpaceOrphanCatcher(
                excludedRooms = spacedRooms,
                instances = persistentListOf(
                    SpaceOrphanCatcher.PerSession(
                        sessionId = spaceSummary.id.sessionId,
                        filterIsDirect = it.filterIsDirect,
                        filterIsInvite = it.filterIsInvite,
                    )
                )
            )
        }

        return SpaceHierarchyItem(
            room = spaceSummary.toScopedRoomSummary(),
            order = order,
            spaces = children,
            directChildren = directChildrenRooms.toImmutableSet(),
            flattenedRooms = (
                // All direct + indirect children rooms
                directChildrenRooms + children.flatMap { it.flattenedRooms }
            ).toImmutableSet(),
            orphanCatcher = (listOfNotNull(directOrphanCatcher) + children.mapNotNull { it.orphanCatcher })
                .flatten()
        )
    }

    @Immutable
    sealed interface AbstractSpaceHierarchyItem {
        val sessionIds: ImmutableList<SessionId>?
        val name: ComposableStringHolder
        val selectionId: String
        val order: SpaceOrder
        val spaces: ImmutableList<SpaceHierarchyItem>
        val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts?
        val enabled: Boolean
        fun applyFilter(
            rooms: List<ScopedRoomSummary>,
            seenRoomInvites: Set<ScopedRoomKey> = emptySet(),
        ): ImmutableList<ScopedRoomSummary>
        fun canHide(spaceUnreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts): Boolean = false
        // To add additional space information independent of the actual space hierarchy, use separate flows to enrich
        fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?): AbstractSpaceHierarchyItem

        fun shouldShow(filterByUnread: Boolean) = enabled && (!filterByUnread || unreadCounts?.let { canHide(it) } != true)
    }

    @Immutable
    data class SpaceHierarchyItem(
        val room: ScopedRoomSummary,
        override val order: SpaceOrder,
        override val spaces: ImmutableList<SpaceHierarchyItem>,
        val directChildren: ImmutableSet<ScopedRoomKey>,
        val flattenedRooms: ImmutableSet<ScopedRoomKey>,
        val orphanCatcher: SpaceOrphanCatcher?,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
        val mergedRooms: ImmutableList<ScopedRoomSummary> = persistentListOf(),
    ) : AbstractSpaceHierarchyItem {
        override val name = room.summary.info.name?.toStringHolder() ?: StringResourceHolder(Res.string.nameless_space_fallback_title)
        override val selectionId = "$REAL_SPACE_ID_PREFIX{${sessionIds.sortedBy(SessionId::value).joinToString(separator = ";")}}:${room.summary.roomId.value}"
        override val enabled = true

        override val sessionIds: ImmutableList<SessionId>
            get() = persistentListOf(room.sessionId, *mergedRooms.map { it.sessionId }.toTypedArray())

        override fun enrich(
            getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?
        ): AbstractSpaceHierarchyItem = copy(
            unreadCounts = getUnreadCounts(this),
            spaces = spaces.map { it.enrich(getUnreadCounts) as SpaceHierarchyItem }.toImmutableList(),
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>) =
            rooms.filter { room ->
                flattenedRooms.contains(room.key) || orphanCatcher?.let { catcher ->
                    catcher.instances.any {
                        it.sessionId == room.sessionId &&
                                (it.filterIsDirect == null || it.filterIsDirect == room.summary.info.isDirect) &&
                                (it.filterIsInvite == null || it.filterIsInvite == (room.summary.info.currentUserMembership == CurrentUserMembership.INVITED))
                    } && !catcher.excludedRooms.contains(room.summary.roomId.value)
                } == true
            }.toImmutableList()
    }

    sealed interface PseudoSpaceIconSource {
        data class Icon(val icon: ImageVector):  PseudoSpaceIconSource
        data class Avatar(val url: String, val sessionId: SessionId): PseudoSpaceIconSource
    }

    @Immutable
    abstract class PseudoSpaceItem(
        val id: String,
        open val icon: PseudoSpaceIconSource,
    ) : AbstractSpaceHierarchyItem {
        override val sessionIds: ImmutableList<SessionId>? = null
        override val selectionId = "$PSEUDO_SPACE_ID_PREFIX$id"
        override val spaces = persistentListOf<SpaceHierarchyItem>()
        abstract override val order: SpaceOrder.ScPrefs
    }

    @Immutable
    data class FavoritesPseudoSpaceItem(
        override val name: StringResourceHolder,
        override val order: SpaceOrder.ScPrefs,
        override val enabled: Boolean,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        ID,
        Icons.Default.Star.spaceIcon(),
    ) {
        companion object {
            const val ID = "fav"
        }
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>) =
            rooms.filter { it.summary.info.isFavorite }.toImmutableList()
    }

    @Immutable
    data class DmsPseudoSpaceItem(
        override val name: StringResourceHolder,
        override val order: SpaceOrder.ScPrefs,
        override val enabled: Boolean,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        ID,
        Icons.Default.Person.spaceIcon(),
    ) {
        companion object {
            const val ID = "dm"
        }
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>) =
            rooms.filter { it.summary.info.isDirect }.toImmutableList()
    }

    @Immutable
    data class GroupsPseudoSpaceItem(
        override val name: StringResourceHolder,
        override val order: SpaceOrder.ScPrefs,
        override val enabled: Boolean,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        ID,
        Icons.Default.Groups.spaceIcon(),
    ) {
        companion object {
            const val ID = "group"
        }
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>) =
            rooms.filter { !it.summary.info.isDirect }.toImmutableList()
    }

    @Immutable
    data class SpacelessGroupsPseudoSpaceItem(
        override val name: StringResourceHolder,
        override val order: SpaceOrder.ScPrefs,
        override val enabled: Boolean,
        val excludedRooms: ImmutableSet<String>,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        ID,
        Icons.Default.Tag.spaceIcon(),
    ) {
        companion object {
            const val ID = "spaceless/group"
        }
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>) =
            rooms.filter { !it.summary.info.isDirect && !excludedRooms.contains(it.summary.roomId.value) }.toImmutableList()
    }

    @Immutable
    data class SpacelessPseudoSpaceItem(
        override val name: StringResourceHolder,
        override val order: SpaceOrder.ScPrefs,
        override val enabled: Boolean,
        val excludedRooms: ImmutableSet<String>,
        val conflictsWithSpacelessGroups: Boolean,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        ID,
        if (conflictsWithSpacelessGroups) Icons.Default.Rocket.spaceIcon() else Icons.Default.Tag.spaceIcon(),
    ) {
        companion object {
            const val ID = "spaceless"
        }
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>) =
            rooms.filter { !excludedRooms.contains(it.summary.roomId.value) }.toImmutableList()
    }

    @Immutable
    data class NotificationsPseudoSpaceItem(
        override val name: StringResourceHolder,
        override val order: SpaceOrder.ScPrefs,
        override val enabled: Boolean,
        val clientUnreadCounts: Boolean,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        ID,
        Icons.Default.Notifications.spaceIcon(),
    ) {
        companion object {
            const val ID = "notif"
        }
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>): ImmutableList<ScopedRoomSummary> {
            return if (clientUnreadCounts) {
                rooms.filter {
                    it.summary.info.numUnreadNotifications > 0 || it.summary.info.numUnreadMentions > 0
                        || it.summary.info.isMarkedUnread
                        || (it.summary.info.currentUserMembership == CurrentUserMembership.INVITED && it.key !in seenRoomInvites)
                }
            } else {
                rooms.filter {
                    it.summary.info.notificationCount > 0 || it.summary.info.highlightCount > 0 || it.summary.info.numUnreadMentions > 0
                        || it.summary.info.isMarkedUnread
                        || (it.summary.info.currentUserMembership == CurrentUserMembership.INVITED && it.key !in seenRoomInvites)
                }
            }.toImmutableList()
        }
        override fun canHide(spaceUnreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts): Boolean =
            spaceUnreadCounts.markedUnreadChats == 0L && spaceUnreadCounts.notifiedChats == 0L
    }

    @Immutable
    data class UnreadPseudoSpaceItem(
        override val name: StringResourceHolder,
        override val order: SpaceOrder.ScPrefs,
        override val enabled: Boolean,
        val clientUnreadCounts: Boolean,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        ID,
        Icons.Default.RemoveRedEye.spaceIcon(),
    ) {
        companion object {
            const val ID = "unread"
        }
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>): ImmutableList<ScopedRoomSummary> {
            return if (clientUnreadCounts) {
                rooms.filter { it.summary.info.numUnreadMessages > 0 || it.summary.info.isMarkedUnread || it.summary.info.currentUserMembership == CurrentUserMembership.INVITED }
            } else {
                rooms.filter { it.summary.info.unreadCount > 0 || it.summary.info.isMarkedUnread || it.summary.info.currentUserMembership == CurrentUserMembership.INVITED }
            }.toImmutableList()
        }
        override fun canHide(spaceUnreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts): Boolean =
            spaceUnreadCounts.markedUnreadChats == 0L && spaceUnreadCounts.notifiedChats == 0L && spaceUnreadCounts.unreadChats == 0L
    }

    @Immutable
    data class InvitePseudoSpaceItem(
        override val name: StringResourceHolder,
        override val order: SpaceOrder.ScPrefs,
        override val enabled: Boolean,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        ID,
        Icons.Default.MeetingRoom.spaceIcon(),
    ) {
        companion object {
            const val ID = "invites"
        }
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>): ImmutableList<ScopedRoomSummary> =
            rooms.filter { it.summary.info.currentUserMembership == CurrentUserMembership.INVITED }.toImmutableList()
        override fun canHide(spaceUnreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts): Boolean =
            spaceUnreadCounts.inviteCount == 0L
    }

    @Immutable
    data class JoinedPseudoSpaceItem(
        override val name: StringResourceHolder,
        override val order: SpaceOrder.ScPrefs,
        override val enabled: Boolean,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        ID,
        Icons.Default.ChatBubble.spaceIcon(),
    ) {
        companion object {
            const val ID = "joined"
        }
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>): ImmutableList<ScopedRoomSummary> =
            rooms.filter { it.summary.info.currentUserMembership == CurrentUserMembership.JOINED }.toImmutableList()
    }

    @Immutable
    data class SessionIdPseudoSpaceItem(
        val sessionId: SessionId,
        val avatarUrl: String?,
        override val enabled: Boolean,
        override val name: ComposableStringHolder,
        override val order: SpaceOrder.ScPrefs,
        override val unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts? = null,
    ) : PseudoSpaceItem(
        idFor(sessionId),
        avatarUrl?.let { PseudoSpaceIconSource.Avatar(it, sessionId) } ?: Icons.Default.AccountCircle.spaceIcon(),
    ) {
        companion object {
            const val ID_PREFIX = "account/"
            fun idFor(sessionId: SessionId) = "$ID_PREFIX$sessionId"
        }
        override val sessionIds = persistentListOf(sessionId)
        override fun enrich(getUnreadCounts: (AbstractSpaceHierarchyItem) -> SpaceAggregationDataSource.SpaceUnreadCounts?) = copy(
            unreadCounts = getUnreadCounts(this)
        )
        override fun canHide(spaceUnreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts) = spaceUnreadCounts.isEmptySpace
        override fun applyFilter(rooms: List<ScopedRoomSummary>, seenRoomInvites: Set<ScopedRoomKey>): ImmutableList<ScopedRoomSummary> =
            rooms.filter { it.sessionId == sessionId }.toImmutableList()
    }

    data class SinglePseudoSpaceSettings(
        val enabled: Boolean,
        val order: SpaceOrder.ScPrefs,
    ) {
        companion object {
            fun from(
                enablePref: ScPref<Boolean>,
                orderPref: ScPref<String>,
                lookup: (ScPref<*>) -> Any?,
            ) = SinglePseudoSpaceSettings(
                order = SpaceOrder.ScPrefs(
                    order = orderPref.safeLookup(lookup),
                    pref = orderPref,
                ),
                enabled = enablePref.safeLookup(lookup),
            )
        }
    }

    data class PseudoSpaceSettings(
        val favorites: SinglePseudoSpaceSettings,
        val dms: SinglePseudoSpaceSettings,
        val groups: SinglePseudoSpaceSettings,
        val spacelessGroups: SinglePseudoSpaceSettings,
        val spaceless: SinglePseudoSpaceSettings,
        val notifications: SinglePseudoSpaceSettings,
        val unread: SinglePseudoSpaceSettings,
        val invites: SinglePseudoSpaceSettings,
        val joined: SinglePseudoSpaceSettings,
        val accounts: SinglePseudoSpaceSettings,
        val clientUnreadCounts: Boolean,
    )
}

private fun ImageVector.spaceIcon() = SpaceListDataSource.PseudoSpaceIconSource.Icon(this)

fun ScPreferencesStore.pseudoSpaceSettingsFlow(): Flow<SpaceListDataSource.PseudoSpaceSettings> {
    return combinedSettingFlow { lookup ->
        SpaceListDataSource.PseudoSpaceSettings(
            favorites = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_FAVORITES, ScPrefs.PSEUDO_SPACE_ORDER_FAVORITES, lookup),
            dms = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_DMS, ScPrefs.PSEUDO_SPACE_ORDER_DMS, lookup),
            groups = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_GROUPS, ScPrefs.PSEUDO_SPACE_ORDER_GROUPS, lookup),
            spacelessGroups = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_SPACELESS_GROUPS, ScPrefs.PSEUDO_SPACE_ORDER_SPACELESS_GROUPS, lookup),
            spaceless = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_SPACELESS, ScPrefs.PSEUDO_SPACE_ORDER_SPACELESS, lookup),
            notifications = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_NOTIFICATIONS, ScPrefs.PSEUDO_SPACE_ORDER_NOTIFICATIONS, lookup),
            unread = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_UNREAD, ScPrefs.PSEUDO_SPACE_ORDER_UNREAD, lookup),
            invites = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_INVITES, ScPrefs.PSEUDO_SPACE_ORDER_INVITES, lookup),
            joined = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_JOINED, ScPrefs.PSEUDO_SPACE_ORDER_JOINED, lookup),
            accounts = SpaceListDataSource.SinglePseudoSpaceSettings.from(ScPrefs.PSEUDO_SPACE_ACCOUNTS, ScPrefs.PSEUDO_SPACE_ORDER_ACCOUNTS, lookup),
            clientUnreadCounts = ScPrefs.CLIENT_GENERATED_UNREAD_COUNTS.safeLookup(lookup),
        )
    }
}

fun List<SpaceListDataSource.AbstractSpaceHierarchyItem>.resolveSelection(
    selection: List<String>,
    followWildcards: Boolean = false,
): SpaceListDataSource.AbstractSpaceHierarchyItem? {
    var space: SpaceListDataSource.AbstractSpaceHierarchyItem? = null
    var spaceList = this
    selection.forEach { spaceId ->
        if (followWildcards && spaceId == PSEUDO_SPACE_ID_NO_FILTER) {
            return@forEach
        }
        space = spaceList.find { it.selectionId == spaceId }
        if (space == null) {
            return null
        }
        spaceList = (space as? SpaceListDataSource.SpaceHierarchyItem)?.spaces.orEmpty()
    }
    return space
}

fun List<SpaceListDataSource.AbstractSpaceHierarchyItem>.findInHierarchy(condition: (SpaceListDataSource.AbstractSpaceHierarchyItem) -> Boolean): List<String>? {
    forEach { space ->
        if (condition(space)) {
            return listOf(space.selectionId)
        }
        if (space is SpaceListDataSource.SpaceHierarchyItem) {
            space.spaces.findInHierarchy(condition)?.let {
                return listOf(space.selectionId) + it
            }
        }
    }
    return null
}

fun isSpaceFilterActive(selection: List<String>): Boolean {
    // No need to resolveSelection() the whole hierarchy, checking the first selection is enough
    return selection.firstOrNull()?.startsWith(REAL_SPACE_ID_PREFIX) == true
}

@Composable
fun List<SpaceListDataSource.AbstractSpaceHierarchyItem>.resolveSpaceName(selection: List<String>): ComposableStringHolder? {
    // if this.isEmpty(), spaces are disabled, in which case we want to return null
    if (isEmpty()) {
        return null
    }
    return resolveSelection(selection, followWildcards = true)?.name
        ?: StringResourceHolder(Res.string.pref_space_all_rooms_title)
}

fun ImmutableList<SpaceListDataSource.AbstractSpaceHierarchyItem>.filterByVisible(
    selection: ImmutableList<String>?,
    filterByUnread: Boolean,
): ImmutableList<SpaceListDataSource.AbstractSpaceHierarchyItem> {
    val currentSelection = selection?.firstOrNull()
    return filter { space ->
        space.selectionId == currentSelection || space.shouldShow(filterByUnread)
    }.toImmutableList()
}

fun List<SpaceListDataSource.AbstractSpaceHierarchyItem>.flattenWithParents(
    result: MutableList<Pair<SpaceListDataSource.AbstractSpaceHierarchyItem, MutableList<SpaceListDataSource.AbstractSpaceHierarchyItem>>> = mutableListOf(),
    currentParent: SpaceListDataSource.AbstractSpaceHierarchyItem? = null,
): List<Pair<SpaceListDataSource.AbstractSpaceHierarchyItem, List<SpaceListDataSource.AbstractSpaceHierarchyItem>>> {
    forEach { space ->
        val previouslyAdded = result.find { it.first.selectionId == space.selectionId }
        if (previouslyAdded != null) {
            if (currentParent != null &&
                previouslyAdded.second.none { it.selectionId == currentParent.selectionId }
            ) {
                previouslyAdded.second.add(currentParent)
            }
            return@forEach
        }
        result.add(Pair(space, currentParent?.let { mutableListOf(it) } ?: mutableListOf()))
        space.spaces.flattenWithParents(
            result = result,
            currentParent = space,
        )
    }
    return result
}

fun <T: SpaceListDataSource.AbstractSpaceHierarchyItem>List<T>.filterHierarchical(
    condition: (SpaceListDataSource.AbstractSpaceHierarchyItem) -> Boolean
): List<T> {
    return this.mapNotNull {
        if (!condition(it)) {
            null
        } else if (it is SpaceListDataSource.SpaceHierarchyItem) {
            it.copy(
                spaces = it.spaces.filterHierarchical(condition).toImmutableList(),
            ) as? T
        } else {
            it
        }
    }
}

fun List<SpaceListDataSource.AbstractSpaceHierarchyItem>.findHierarchical(
    condition: (SpaceListDataSource.AbstractSpaceHierarchyItem) -> Boolean
): SpaceListDataSource.AbstractSpaceHierarchyItem? {
    return firstNotNullOfOrNull {
        if (condition(it)) {
            it
        } else if (it is SpaceListDataSource.SpaceHierarchyItem) {
            it.spaces.findHierarchical(condition)
        } else {
            null
        }
    }
}

fun List<SpaceOrphanCatcher>.flatten(): SpaceOrphanCatcher? {
    var catcher: SpaceOrphanCatcher? = null
    forEach { item ->
        catcher = catcher?.let {
            SpaceOrphanCatcher(
                // Supposedly identical which rooms are not space orphans, so no need to merge excludedRooms
                excludedRooms = item.excludedRooms,
                instances = (it.instances + item.instances).toPersistentList(),
            )
        } ?: item
    }
    return catcher
}
