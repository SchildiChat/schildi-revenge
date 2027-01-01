package chat.schildi.revenge.model.order

import androidx.lifecycle.viewModelScope
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.UiState
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.flatMerge
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.media.MediaSource
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.launchIn
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.stateIn

class AccountOrderViewModel : OrderViewModel<SessionId>(saveNonSuspend = true) {

    override val sessionId = null
    override val showsAvatars = true

    private val accounts = UiState.combinedSessions.flatMerge(
        map = {
            it.client.userProfile
        },
        merge = {
            it.toPersistentList()
        },
        onEmpty = { persistentListOf() },
    )
        .flowOn(Dispatchers.Default)
        .stateIn(viewModelScope, SharingStarted.Lazily, null)

    init {
        combine(
            accounts,
            UiState.appStateStore.sessionIdComparator,
        ) { accounts, comparator ->
            accounts ?: return@combine persistentListOf()
            accounts.sortedWith { l, r ->
                comparator.compare(l.userId, r.userId)
            }.map { account ->
                OrderItem(
                    id = account.userId,
                    title = account.userId.value.toStringHolder(),
                    description = account.displayName?.toStringHolder(),
                    avatar = account.avatarUrl?.let(::MediaSource),
                    sessionId = account.userId,
                )
            }.toPersistentList()
        }.distinctUntilChanged().onEach {
            orderItemsLocalEcho.emit(it)
        }.launchIn(viewModelScope)
    }

    override fun persistMoveNonSuspend(
        context: ActionContext,
        reorderedItems: List<OrderItem<SessionId>>,
        changes: List<Pair<SessionId, Int>>
    ) {
        UiState.appStateStore.persistAccountOrder(reorderedItems.map { it.id.value })
    }
}
