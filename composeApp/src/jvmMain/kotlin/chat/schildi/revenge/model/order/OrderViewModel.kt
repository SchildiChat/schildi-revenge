package chat.schildi.revenge.model.order

import androidx.compose.ui.graphics.vector.ImageVector
import androidx.lifecycle.ViewModel
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.revenge.GlobalActionsScope
import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.KeyboardActionProvider
import chat.schildi.revenge.compose.destination.order.OrderActionProvider
import chat.schildi.revenge.config.keybindings.Action
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.media.MediaSource
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.toImmutableList
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.onEach
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlin.time.Duration.Companion.milliseconds

data class OrderItem<T>(
    val id: T,
    val title: ComposableStringHolder,
    val description: ComposableStringHolder? = null,
    val avatar: MediaSource? = null,
    val icon: ImageVector? = null,
    val sessionId: SessionId? = null,
    val renderKey: String = id.toString(),
    val sourceOrderKey: String? = null,
)

@OptIn(FlowPreview::class)
abstract class OrderViewModel<T>(
    val saveNonSuspend: Boolean = false,
) : ViewModel() {
    protected val orderItemsLocalEcho = MutableStateFlow<ImmutableList<OrderItem<T>>?>(null)
    val orderItems = orderItemsLocalEcho.asStateFlow()

    private val _pendingChanges = MutableStateFlow<List<Pair<T, Int>>>(emptyList())
    protected val pendingChanges = _pendingChanges.asStateFlow()
    private val _writeInProgress = MutableStateFlow<Set<T>>(emptySet())
    protected val writeInProgress = _writeInProgress.asStateFlow()
    private val asyncWriteLock = Mutex()

    private val isDragInProgress = MutableStateFlow(false)
    private val moveSignals = MutableSharedFlow<Unit>(replay = 1)

    abstract val sessionId: SessionId?
    abstract val showsAvatars: Boolean

    suspend fun observePendingChangesForAutoSave(context: ActionContext) {
        combine(isDragInProgress, moveSignals) { dragging, _ ->
            dragging
        }
            .debounce(500.milliseconds)
            .filter { !it }
            .onEach {
                persistLocalEchoState(context)
            }.collect()
    }

    fun move(context: ActionContext, id: T, offset: Int): Boolean {
        val items = orderItems.value?.toMutableList() ?: return false
        val from = items.indexOfFirst { it.id == id }
        val to = from + offset
        if (from < 0 || to !in items.indices || from == to) return false
        items.add(to, items.removeAt(from))
        orderItemsLocalEcho.value = items.toImmutableList()
        if (saveNonSuspend) {
            persistMoveNonSuspend(context, items, listOf(id to offset))
        } else {
            _pendingChanges.update { it + (id to offset) }
            moveSignals.tryEmit(Unit)
        }
        return true
    }

    fun move(context: ActionContext, from: Int, to: Int): Boolean {
        val items = orderItems.value?.toMutableList() ?: return false
        val id = items.getOrNull(from)?.id ?: return false
        if (to !in items.indices || from == to) return false
        items.add(to, items.removeAt(from))
        orderItemsLocalEcho.value = items.toImmutableList()
        val offset = to - from
        if (saveNonSuspend) {
            persistMoveNonSuspend(context, items, listOf(id to offset))
        } else {
            _pendingChanges.update { it + (id to offset) }
            moveSignals.tryEmit(Unit)
        }
        return true
    }

    fun onDragStart() {
        isDragInProgress.value = true
    }

    fun onDragEnd() {
        isDragInProgress.value = false
        if (!saveNonSuspend) {
            moveSignals.tryEmit(Unit)
        }
    }

    fun onDispose(context: ActionContext) {
        isDragInProgress.value = false
        if (!saveNonSuspend && pendingChanges.value.isNotEmpty()) {
            persistLocalEchoState(context)
        }
    }

    private fun persistLocalEchoState(context: ActionContext) {
        val items = orderItemsLocalEcho.value ?: return
        val snapshot = pendingChanges.value
        if (snapshot.isNotEmpty()) {
            persistMoveAsync(context, items, snapshot)
        }
    }

    open fun getItemKeyboardActionProvider(item: OrderItem<T>): KeyboardActionProvider<out Action> =
        getKeyboardActionProviderForOrderItem(item)

    protected fun getKeyboardActionProviderForOrderItem(
        item: OrderItem<T>,
    ) = OrderActionProvider { context, offset ->
        move(context, item.id, offset)
    }

    private fun persistMoveAsync(
        context: ActionContext,
        items: List<OrderItem<T>>,
        changes: List<Pair<T, Int>>,
    ) {
        if (changes.isEmpty()) {
            return
        }
        if (saveNonSuspend) {
            persistMoveNonSuspend(context, items, changes)
        } else {
            GlobalActionsScope.launch(Dispatchers.IO) {
                asyncWriteLock.withLock {
                    val affectedIds = changes.map { it.first }.toSet()
                    var toPersist = emptyList<Pair<T, Int>>()
                    try {
                        // Set write in progress first before clearing pending changes, so downstream
                        // consumers don't see both empty at the same time while blocking server-side updates.
                        _writeInProgress.update {
                            it + affectedIds
                        }
                        _pendingChanges.update {
                            toPersist = it.takeWhile { it.first in affectedIds }
                            it.drop(toPersist.size)
                        }
                        persistMove(context, toPersist)
                    } finally {
                        _writeInProgress.update {
                            it - affectedIds
                        }
                    }
                }
            }
        }
    }

    protected open suspend fun persistMove(
        context: ActionContext,
        changes: List<Pair<T, Int>>,
    ) {
        throw NotImplementedError("Subclass did not implement this function")
    }

    protected open fun persistMoveNonSuspend(
        context: ActionContext,
        reorderedItems: List<OrderItem<T>>,
        changes: List<Pair<T, Int>>,
    ) {
        throw NotImplementedError("Subclass did not implement this function")
    }

}
