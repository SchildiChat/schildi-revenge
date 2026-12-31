package chat.schildi.revenge.compose.destination.conversation

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.draganddrop.dragAndDropTarget
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draganddrop.DragAndDropEvent
import androidx.compose.ui.draganddrop.DragAndDropTarget
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.platform.LocalDensity
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.revenge.Anim
import chat.schildi.revenge.model.conversation.ConversationViewModel
import chat.schildi.revenge.Destination
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.LocalDestinationState
import chat.schildi.revenge.LocalMatrixBodyDrawStyle
import chat.schildi.revenge.LocalMatrixBodyFormatter
import chat.schildi.revenge.NavigationPreference
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.LocalKeyboardActionHandler
import chat.schildi.revenge.actions.LocalKeyboardActionProvider
import chat.schildi.revenge.actions.LocalListActionProvider
import chat.schildi.revenge.actions.LocalRoomContextSuggestionsProvider
import chat.schildi.revenge.actions.LocalUserIdSuggestionsProvider
import chat.schildi.revenge.actions.currentActionContext
import chat.schildi.revenge.actions.hierarchicalKeyboardActionProvider
import chat.schildi.revenge.actions.rememberListActions
import chat.schildi.revenge.compose.components.rememberLazyListStateKeyed
import chat.schildi.revenge.compose.composer.ComposerRow
import chat.schildi.revenge.compose.destination.SplashScreenContent
import chat.schildi.revenge.compose.destination.conversation.event.EventHighlight
import chat.schildi.revenge.compose.destination.conversation.event.message.LocalUrlPreviewStateProvider
import chat.schildi.revenge.compose.destination.conversation.event.sender.LocalUserMenuContext
import chat.schildi.revenge.compose.destination.conversation.event.sender.UserMenuContext
import chat.schildi.revenge.compose.destination.conversation.virtual.PagingIndicator
import chat.schildi.revenge.compose.destination.split.requireSinglePaneLayout
import chat.schildi.revenge.compose.focus.FocusContainer
import chat.schildi.revenge.compose.focus.shouldAutoRequestFocus
import chat.schildi.revenge.compose.search.LocalSearchProvider
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.config.keybindings.DestinationEnum
import chat.schildi.revenge.matrixBodyDrawStyle
import chat.schildi.revenge.matrixBodyFormatter
import chat.schildi.revenge.model.CheckpointLoadState
import chat.schildi.revenge.model.LoadCheckPoint
import chat.schildi.revenge.model.LocalMediaPolicy
import chat.schildi.revenge.model.conversation.EventJumpTarget
import chat.schildi.revenge.model.conversation.LocalEventActionViewModel
import chat.schildi.revenge.preferences.value
import chat.schildi.revenge.publishTitle
import chat.schildi.revenge.viewModelKey
import chat.schildi.theme.LocalMessageStyle
import co.touchlab.kermit.Logger
import io.element.android.libraries.matrix.api.room.CreateTimelineParams
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.timeline.MatrixTimelineItem
import io.element.android.libraries.matrix.api.timeline.Timeline
import io.element.android.libraries.matrix.api.timeline.item.event.EventOrTransactionId
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.flow.first
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_jump_to_bottom
import shire.res.generated.resources.action_jump_to_unread
import kotlin.math.absoluteValue
import kotlin.math.sign

@Composable
fun ConversationScreen(
    destination: Destination.Conversation,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
) {
    if (!destination.preferDetailsPane && requireSinglePaneLayout(DestinationEnum.ConversationDetailsSplit, ScPrefs.PREFER_CONVERSATION_DETAILS_SPLIT) { conversation ->
            Destination.ConversationDetailsMultiPane(
                conversation = conversation,
            )
        }) {
        return
    }

    val keyHandler = LocalKeyboardActionHandler.current
    val viewModel: ConversationViewModel = viewModel(
        key = viewModelKey(destination),
        factory = ConversationViewModel.factory(
            destination.sessionId,
            destination.roomId,
            destination.timelineParams,
            destination.alias,
            destination.joinServerNames,
            destination.preferOpenAtUnread,
        )
    )

    publishTitle(viewModel)

    DisposableEffect(Unit) {
        onDispose {
            viewModel.onUiDispose()
        }
    }

    BoxWithConstraints(
        modifier.fillMaxSize().let {
            if (viewModel.modeSupportsComposer) {
                it.safeDrawingPadding()
            } else {
                it.windowInsetsPadding(
                    WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
                )
            }
        },
        contentAlignment = Alignment.Center,
    ) {
        val contentHeight = maxHeight
        val density = LocalDensity.current

        val timelineItems = viewModel.timelineItemsState.collectAsState().value?.items
        val debugLines = if (ScPrefs.SHOW_DEV_INFOS.value()) {
            viewModel.debugLines.collectAsState().value
        } else {
            null
        }
        val forwardPaginationStatus = viewModel.forwardPaginationStatus.collectAsState(null).value
        val backwardPaginationStatus = viewModel.backwardPaginationStatus.collectAsState(null).value
        val showBackwardPagingIndicator = backwardPaginationStatus?.hasMoreToLoad == true
        val showForwardPagingIndicator = forwardPaginationStatus?.hasMoreToLoad == true
        val timestampSettings = viewModel.timestampSettings.collectAsState().value

        val roomInfo = viewModel.roomInfo.collectAsState().value
        val roomPreview = viewModel.roomPreview.collectAsState().value
        val loadState = viewModel.loadState.collectAsState().value
        val activeTimelineState = viewModel.activeTimelineState.collectAsState().value
        val isLive = activeTimelineState?.isLive != false

        // From room links we may not know if it's a space or other special type of room pre-join,
        // so allow re-navigating once we know
        if (destination.allowRoomTypeBasedReNavigation && roomInfo != null) {
            val destinationStateHolder = LocalDestinationState.current
            val isSpace = roomInfo.isSpace
            LaunchedEffect(isSpace, roomInfo.currentUserMembership) {
                if (isSpace && roomInfo.currentUserMembership == CurrentUserMembership.JOINED) {
                    destinationStateHolder?.navigate(
                        Destination.SpaceDiscovery(destination.sessionId, destination.roomId),
                        NavigationPreference.REPLACE,
                    )
                    return@LaunchedEffect
                }
            }
        }

        if (timelineItems == null) {
            val isRoomPreview = when {
                roomInfo != null -> roomInfo.currentUserMembership != CurrentUserMembership.JOINED
                roomPreview != null -> roomPreview.membership != CurrentUserMembership.JOINED
                loadState.any {
                    it.checkpoint is LoadCheckPoint.RoomPreview && it.state == CheckpointLoadState.FAILED
                } -> true
                else -> false
            }
            if (isRoomPreview) {
                RoomPreviewScreen(roomInfo, roomPreview, viewModel, Modifier.fillMaxSize(), contentModifier)
            } else {
                SplashScreenContent(contentModifier, viewModel.loadState)
            }
            return@BoxWithConstraints
        }

        val actionContext = currentActionContext()
        var isDragging by remember { mutableStateOf(false) }
        val dragAlpha = animateFloatAsState(if (isDragging) Dimens.Editable.IN_PROGRESS_ALPHA else 1f)
        val fileDragTarget = remember {
            object : DragAndDropTarget {
                override fun onEntered(event: DragAndDropEvent) {
                    Logger.withTag("DnD").d { "Entered $event" }
                    isDragging = true
                }
                override fun onExited(event: DragAndDropEvent) {
                    Logger.withTag("DnD").d { "Exited $event" }
                    isDragging = false
                }
                override fun onDrop(event: DragAndDropEvent): Boolean {
                    isDragging = false
                    val file = event.firstDroppedFile()
                    Logger.withTag("DnD").d { "Received drop $event, file ${file != null}" }
                    return if (file != null) {
                        viewModel.attachFile(actionContext, file)
                    } else {
                        false
                    }
                }
            }
        }

        var lastListOffset by remember(destination) { mutableStateOf(Triple(0, 0, -1)) }
        var scrolledToEvent by remember(destination) { mutableStateOf<EventJumpTarget?>(null) }
        val targetEvent = viewModel.targetEvent.collectAsState().value
        var allowPaginateAfterInitialLoad by remember(destination, targetEvent) {
            Logger.withTag("ConversationScreen").w("Loading for $targetEvent ($scrolledToEvent)")
            mutableStateOf(
                targetEvent == null ||
                        targetEvent == scrolledToEvent ||
                        (targetEvent as? EventJumpTarget.Index)?.index == 0
            )
        }
        val initialListOffset = if (targetEvent != null && targetEvent != scrolledToEvent && timelineItems.isNotEmpty()) {
            val index = when(targetEvent) {
                is EventJumpTarget.Event -> remember(targetEvent, timelineItems) {
                    timelineItems.indexOfFirst { item ->
                        (item.item as? MatrixTimelineItem.Event)?.eventId == targetEvent.eventId
                    }.takeIf { it >= 0 }?.let { timelineItems.lastIndex - it }
                }
                is EventJumpTarget.Index -> targetEvent.index.takeIf {
                    forwardPaginationStatus?.hasMoreToLoad == false && it in 0..<timelineItems.size
                }
            }
            val resolved = index?.let {
                val offset = density.run { contentHeight.roundToPx() } / 2
                Triple(it, -offset, targetEvent.renavigationCount)
            }
            SideEffect(destination, targetEvent, timelineItems, resolved) {
                if (resolved == null) {
                    Logger.withTag("ConversationScreen").w("Cannot find target event $targetEvent in ${timelineItems.size} items")
                } else {
                    Logger.withTag("ConversationScreen").d("Targetting $index for $targetEvent")
                    lastListOffset = resolved
                    scrolledToEvent = targetEvent
                }
                allowPaginateAfterInitialLoad = true
            }
            resolved ?: lastListOffset
        } else {
            lastListOffset
        }

        SideEffect(initialListOffset) {
            Logger.withTag("ConversationScreen").w("Init list state for $initialListOffset")
        }
        val listState = rememberLazyListStateKeyed(
            destination,
            initialListOffset,
            initialFirstVisibleItemIndex = initialListOffset.first,
            initialFirstVisibleItemScrollOffset = initialListOffset.second,
        )

        val timelineFitsScreen = remember { mutableStateOf(true) }
        LaunchedEffect(listState, timelineItems) {
            snapshotFlow {
                listState.layoutInfo.visibleItemsInfo
            }.collect { visible ->
                timelineFitsScreen.value = visible.size >= timelineItems.size
            }
        }

        TimelinePaginationEffect(
            listState = listState,
            timeline = activeTimelineState?.preferredTimeline,
            itemCount = timelineItems.size,
            enabled = allowPaginateAfterInitialLoad || timelineItems.isEmpty(),
            direction = Timeline.PaginationDirection.BACKWARDS,
            status = backwardPaginationStatus,
            paginate = viewModel::paginateBackward,
        )
        TimelinePaginationEffect(
            listState = listState,
            timeline = activeTimelineState?.preferredTimeline,
            itemCount = timelineItems.size,
            enabled = allowPaginateAfterInitialLoad || timelineItems.isEmpty(),
            direction = Timeline.PaginationDirection.FORWARDS,
            status = forwardPaginationStatus,
            paginate = viewModel::paginateForward,
        )

        // Provider will be null if not allowed via settings
        val urlPreviewProvider = viewModel.urlPreviewStateProvider.collectAsState().value
        // Prefetch url preview metadata a window ahead of the visible items so we can avoid some visual jumps
        if (urlPreviewProvider != null) {
            LaunchedEffect(listState, urlPreviewProvider, timelineItems) {
                snapshotFlow {
                    listState.layoutInfo.visibleItemsInfo
                        .map { it.index }
                        .takeIf { it.isNotEmpty() }
                        ?.let { it.min() to it.max() }
                }.collect { visibleRange ->
                    visibleRange?.let { (lo, hi) ->
                        viewModel.prefetchUrlPreviews(lo, hi)
                    }
                }
            }
        }

        val isReadMarkerVisible = remember { mutableStateOf(false) }
        val isBottomVisible = remember { mutableStateOf(true) }

        val messageStyle = LocalMessageStyle.current.let {
            if (roomInfo?.isDirect == true) {
                it.maybeHideIncomingSender(
                    maxWidth,
                    isUniqueSender = roomInfo.joinedMembersCount == 2L,
                )
            } else {
                it
            }
        }

        val listAction = rememberListActions(listState, isReverseList = true)
        val roomMembersById = viewModel.roomMembersById.collectAsState()
        FocusContainer(
            LocalThreadId provides viewModel.threadId.collectAsState().value,
            LocalSearchProvider provides viewModel,
            LocalEventActionViewModel provides viewModel,
            LocalKeyboardActionProvider provides
                    viewModel.actionProvider.hierarchicalKeyboardActionProvider(),
            LocalUrlPreviewStateProvider provides urlPreviewProvider,
            LocalUserIdSuggestionsProvider provides viewModel,
            LocalRoomContextSuggestionsProvider provides viewModel.roomContextSuggestionsProvider,
            LocalListActionProvider provides listAction,
            LocalMatrixBodyFormatter provides matrixBodyFormatter(),
            LocalMatrixBodyDrawStyle provides matrixBodyDrawStyle(),
            LocalMediaPolicy provides viewModel.mediaPolicy.collectAsState().value,
            LocalMessageStyle provides messageStyle,
            LocalUserMenuContext provides UserMenuContext(
                sessionId = viewModel.sessionId,
                roomId = viewModel.roomId,
                roomMembersById = roomMembersById.value,
                permissions = viewModel.roomMemberPermissions.collectAsState().value,
            ),
            role = FocusRole.DESTINATION_ROOT_CONTAINER,
            modifier = Modifier.fillMaxSize(),
        ) {
            val highlightedJumpTargetEventId = (targetEvent as? EventJumpTarget.Event)?.let {
                if (it.highlight) {
                    it.eventId
                } else {
                    null
                }
            }
            val highlightedActionEventId = viewModel.highlightedActionEventId.collectAsState().value
            Column(contentModifier
                .fillMaxSize()
                .alpha(dragAlpha.value)
                .dragAndDropTarget(
                    shouldStartDragAndDrop = { event ->
                        event.hasDroppedFiles()
                    },
                    target = fileDragTarget,
                ),
            ) {
                ConversationTopNavigation(
                    viewModel,
                    hasTimeline = true,
                    compact = this@BoxWithConstraints.maxWidth < Dimens.compactActionBarThreshold,
                )

                ConversationTopDebugHeader(viewModel, Modifier.fillMaxWidth())

                // Box for list + floating header overlay
                Box(
                    Modifier.fillMaxWidth().weight(1f),
                ) {
                    // Reverse layout helps with stick-to-bottom while paging backwards or receiving messages
                    val renderedItems = remember(timelineItems) {
                        timelineItems.reversed().toPersistentList()
                    }

                    // Track whether we see bottom or latest read message for jump-to-message FABs
                    val fullyReadEvent = viewModel.cachedFullyRead.collectAsState().value
                    LaunchedEffect(listState, fullyReadEvent, renderedItems, isLive) {
                        snapshotFlow {
                            val visible = listState.layoutInfo.visibleItemsInfo
                            val bottom = isLive && visible.firstOrNull()?.index?.let { it <= 1 } != false
                            // No read marker known counts as "visible" since we cannot jump to it anyway
                            val readMarker = fullyReadEvent?.readMarker == null || visible.any {
                                fullyReadEvent.has((renderedItems.getOrNull(it.index)?.item as? MatrixTimelineItem.Event)?.eventId)
                            }
                            Pair(bottom, readMarker)
                        }.collect {
                            isBottomVisible.value = it.first
                            isReadMarkerVisible.value = it.second
                        }
                    }

                    val shouldTrackLatestRead = when (viewModel.timelineParams) {
                        null,
                        is CreateTimelineParams.Focused,
                        is CreateTimelineParams.Threaded -> true
                        else -> false
                    }
                    if (ScPrefs.AUTO_MARK_AS_READ_TRIGGER.value() != ScPrefs.AutoMarkAsReadTrigger.NEVER.name &&
                        shouldTrackLatestRead &&
                        allowPaginateAfterInitialLoad
                    ) {
                        LaunchedEffect(listState, renderedItems) {
                            snapshotFlow {
                                listState.layoutInfo.visibleItemsInfo
                                    .sortedBy { it.index }
                                    .firstNotNullOfOrNull {
                                        // Require bottom on screen
                                        if (it.offset < 0)
                                            null
                                        else
                                            (renderedItems.getOrNull(it.index)?.item as? MatrixTimelineItem.Event)?.eventId
                                    }
                            }.collect { eventId ->
                                if (eventId != null) {
                                    viewModel.trackSeenMessage(eventId, renderedItems)
                                }
                            }
                        }
                    }

                    LazyColumn(
                        Modifier.fillMaxSize(),
                        reverseLayout = true,
                        state = listState,
                        contentPadding = if (viewModel.modeSupportsComposer) {
                            PaddingValues()
                        } else {
                            WindowInsets.navigationBars
                                .only(WindowInsetsSides.Bottom)
                                .asPaddingValues()
                        }
                    ) {
                        itemsIndexed(
                            renderedItems,
                            key = { index, item ->
                                when (item.item) {
                                    is MatrixTimelineItem.Event -> item.item.eventId ?: item.item.transactionId ?: index
                                    MatrixTimelineItem.Other -> index
                                    is MatrixTimelineItem.Virtual -> item.item.uniqueId
                                }
                            },
                        ) { index, item ->
                            // Reversed list, let's not confuse us too much and still say "previous = older"
                            val next = renderedItems.getOrNull(index - 1)
                            val previous = renderedItems.getOrNull(index + 1)
                            val highlight = when {
                                item.item !is MatrixTimelineItem.Event -> EventHighlight.NONE
                                highlightedActionEventId is EventOrTransactionId.Event &&
                                        item.item.eventId == highlightedActionEventId.eventId -> EventHighlight.ACTION_TARGET

                                highlightedActionEventId is EventOrTransactionId.Transaction &&
                                        item.item.transactionId == highlightedActionEventId.id -> EventHighlight.ACTION_TARGET

                                highlightedJumpTargetEventId != null && item.item.eventId == highlightedJumpTargetEventId -> EventHighlight.JUMP_TARGET
                                else -> EventHighlight.NONE
                            }
                            // Reverse list causes reverses indices
                            val currentDebugLines = debugLines?.get(timelineItems.size - index - 1) ?: persistentListOf()
                            ConversationItemRow(
                                viewModel = viewModel,
                                item = item,
                                next = next,
                                previous = previous,
                                previousEvent = getNextItem(
                                    index,
                                    renderedItems::getOrNull,
                                ) {
                                    it.item is MatrixTimelineItem.Event
                                }.first?.item as? MatrixTimelineItem.Event,
                                roomMembersById = roomMembersById.value,
                                highlight = highlight,
                                timestampSettings = timestampSettings,
                                showBackwardPagingIndicator = showBackwardPagingIndicator,
                                showForwardPagingIndicator = showForwardPagingIndicator,
                                debugSeparatorLines = currentDebugLines.toPersistentList(),
                            )
                        }
                        if (renderedItems.isEmpty() && showBackwardPagingIndicator) {
                            item {
                                PagingIndicator(Modifier.padding(vertical = Dimens.windowPadding))
                            }
                        }
                    }

                    if (ScPrefs.FLOATING_DATE.value()) {
                        FloatingDateHeader(listState, renderedItems)
                    }

                    // Jump-to-message FABs
                    val bottomItem = if (isLive) getNextItem(
                        0,
                        renderedItems::getOrNull,
                    ) {
                        it.item is MatrixTimelineItem.Event
                    }.first?.item as? MatrixTimelineItem.Event else null
                    val showJumpToUnread = when (viewModel.timelineParams) {
                        null,
                        is CreateTimelineParams.Focused -> fullyReadEvent != null &&
                                !isReadMarkerVisible.value &&
                                // Keep UI clean while at the bottom
                                !isBottomVisible.value &&
                                // If bottom-most message is already the latest read, then the jump-to-bottom button is enough for that
                                !fullyReadEvent.has(bottomItem?.eventId)
                        else -> false
                    }
                    val showJumpToBottom = !isBottomVisible.value ||
                            (activeTimelineState?.isMerged == true && timelineFitsScreen.value)
                    Column(
                        modifier = Modifier.align(Alignment.BottomEnd).padding(Dimens.windowPadding),
                        verticalArrangement = Dimens.verticalArrangement,
                    ) {
                        val showAnyFabs = !keyHandler.keyboardPrimaryWithoutSettingOverride.collectAsState().value
                        TimelineJumpFab(
                            Icons.Outlined.Visibility,
                            stringResource(Res.string.action_jump_to_unread),
                            action = Action.Conversation.JumpToFullyRead,
                            isVisible = showAnyFabs && showJumpToUnread,
                        )
                        TimelineJumpFab(
                            Icons.Default.KeyboardArrowDown,
                            stringResource(Res.string.action_jump_to_bottom),
                            action = Action.Conversation.JumpToBottom,
                            isVisible = showAnyFabs && showJumpToBottom,
                        )
                    }
                }

                val identityStateViolations = viewModel.identityStateViolations.collectAsState(null).value ?: persistentListOf()
                IdentityStateChangesRow(
                    identityStateViolations,
                    roomMembersById.value,
                    acknowledge = { viewModel.acknowledgeIdentityStateChange(actionContext, it) },
                )

                RoomUpgradeRow(viewModel)

                val shouldShowComposer = viewModel.shouldShowComposer.collectAsState().value
                val shouldAutoFocusComposer = FocusRole.MESSAGE_COMPOSER.shouldAutoRequestFocus()
                LaunchedEffect(shouldShowComposer) {
                    if (shouldShowComposer && shouldAutoFocusComposer) {
                        keyHandler.focusByRole(FocusRole.MESSAGE_COMPOSER)
                    }
                }
                AnimatedVisibility(
                    visible = shouldShowComposer,
                    enter = slideInVertically(tween(Anim.DURATION)) { it } +
                            expandVertically(tween(Anim.DURATION), expandFrom = Alignment.Bottom),
                    exit = slideOutVertically(tween(Anim.DURATION)) { it } +
                            shrinkVertically(tween(Anim.DURATION), shrinkTowards = Alignment.Bottom),
                ) {
                    ComposerRow(viewModel)
                }
            }
        }
    }
}

@Composable
private fun TimelinePaginationEffect(
    listState: LazyListState,
    timeline: Timeline?,
    itemCount: Int,
    enabled: Boolean,
    direction: Timeline.PaginationDirection,
    status: Timeline.PaginationStatus?,
    paginate: suspend () -> Result<Boolean>?,
) {
    val currentItemCount by rememberUpdatedState(itemCount)
    val currentEnabled by rememberUpdatedState(enabled)
    val currentStatus by rememberUpdatedState(status)
    val currentPaginate by rememberUpdatedState(paginate)

    LaunchedEffect(listState, timeline, direction) {
        fun paginationDemand(): Triple<Int?, Int, Boolean> {
            val visible = listState.layoutInfo.visibleItemsInfo
            val index = when (direction) {
                Timeline.PaginationDirection.BACKWARDS -> visible.lastOrNull()?.index
                Timeline.PaginationDirection.FORWARDS -> visible.firstOrNull()?.index
            }
            return Triple(index, currentItemCount, currentEnabled)
        }

        snapshotFlow { paginationDemand() }.collect {
            while (true) {
                val demand = paginationDemand()
                val (index, count, allowed) = demand
                val nearEdge = count == 0 || index != null && when (direction) {
                    Timeline.PaginationDirection.BACKWARDS -> index >= count - 3
                    Timeline.PaginationDirection.FORWARDS -> index <= 3
                }
                if (!allowed || !nearEdge) return@collect

                val paginationStatus = snapshotFlow { currentStatus }
                    .first { it != null && !it.isPaginating }
                if (paginationDemand() != demand) continue
                if (paginationStatus?.canPaginate != true) return@collect

                Logger.withTag("ConversationScreen")
                    .d("Paginate $direction via $index/$count, $paginationStatus")
                if (currentPaginate()?.isSuccess != true) return@collect

                // Let composition and layout catch up before requesting another page.
                withFrameNanos { }
            }
        }
    }
}

private inline fun <T>getNextItem(
    currentIndex: Int,
    peek: (Int) -> T?,
    direction: Int = 1,
    limit: Int = 100,
    predicate: (T) -> Boolean = { true },
): Pair<T?, Int?> {
    var count = direction.absoluteValue
    val step = direction.sign
    var index = currentIndex
    for (i in 0..limit) {
        index += step
        val item = peek(index) ?: return Pair(null, null)
        if (predicate(item)) {
            count--
            if (count == 0) {
                return Pair(item, index)
            }
        }
    }
    return Pair(null, null)
}
