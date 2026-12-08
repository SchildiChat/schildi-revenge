package chat.schildi.revenge.compose.destination.order

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.VisibilityThreshold
import androidx.compose.animation.core.spring
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.resources.ComposableStringHolder
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.LocalListActionProvider
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.actions.currentActionContext
import chat.schildi.revenge.actions.hierarchicalKeyboardActionProvider
import chat.schildi.revenge.actions.rememberListActions
import chat.schildi.revenge.compose.components.AvatarImage
import chat.schildi.revenge.compose.components.EmptyListScreen
import chat.schildi.revenge.compose.components.LocalSessionId
import chat.schildi.revenge.compose.components.TopNavigation
import chat.schildi.revenge.compose.components.TopNavigationCloseOrNavigateToInboxIcon
import chat.schildi.revenge.compose.components.TopNavigationTitle
import chat.schildi.revenge.compose.focus.FocusContainer
import chat.schildi.revenge.compose.focus.keyFocusable
import chat.schildi.revenge.model.order.OrderItem
import chat.schildi.revenge.model.order.OrderViewModel
import chat.schildi.revenge.preferences.value
import chat.schildi.theme.scExposures
import org.jetbrains.compose.resources.stringResource
import sh.calvin.reorderable.ReorderableCollectionItemScope
import sh.calvin.reorderable.ReorderableItem
import sh.calvin.reorderable.rememberReorderableLazyListState
import shire.res.generated.resources.Res
import shire.res.generated.resources.hint_drag_to_reorder

@Composable
internal fun <T>OrderScreen(
    viewModel: OrderViewModel<T>,
    title: String,
    emptyTitle: ComposableStringHolder,
    emptyIcon: Painter,
    modifier: Modifier,
    contentModifier: Modifier,
    hint: @Composable () -> Unit = {},
) {
    val items = viewModel.orderItems.collectAsState().value
    val listState = rememberLazyListState()
    val actionContext = currentActionContext()
    val reorderableLazyListState = rememberReorderableLazyListState(listState) { from, to ->
        viewModel.move(actionContext, from = from.index, to = to.index)
    }
    if (!viewModel.saveNonSuspend) {
        DisposableEffect(viewModel, actionContext) {
            onDispose { viewModel.onDispose(actionContext) }
        }
        LaunchedEffect(viewModel) {
            viewModel.observePendingChangesForAutoSave(actionContext)
        }
    }
    FocusContainer(
        LocalListActionProvider provides rememberListActions(listState),
        modifier = modifier.windowInsetsPadding(
            WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
        ).fillMaxSize(),
        role = FocusRole.DESTINATION_ROOT_CONTAINER,
    ) {
        Column {
            TopNavigation {
                TopNavigationTitle(title)
                TopNavigationCloseOrNavigateToInboxIcon()
            }
            hint()
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                if (items.isNullOrEmpty()) {
                    EmptyListScreen(
                        title = emptyTitle,
                        icon = emptyIcon,
                        isSearching = false,
                        isLoading = items == null,
                        modifier = contentModifier,
                    )
                } else {
                    LazyColumn(
                        modifier = contentModifier,
                        state = listState,
                        contentPadding = WindowInsets.navigationBars
                            .only(WindowInsetsSides.Bottom)
                            .asPaddingValues(),
                    ) {
                        items(items, key = { it.renderKey }) { item ->
                            ReorderableItem(
                                reorderableLazyListState,
                                key = item.renderKey,
                                animateItemModifier = Modifier.animateItem(
                                    placementSpec = spring(
                                        stiffness = Spring.StiffnessMedium,
                                        visibilityThreshold = IntOffset.VisibilityThreshold,
                                    ),
                                ),
                            ) {
                                OrderListRow(
                                    item,
                                    viewModel,
                                    Modifier.longPressDraggableHandle(
                                        onDragStarted = {
                                            viewModel.onDragStart()
                                        },
                                        onDragStopped = {
                                            viewModel.onDragEnd()
                                        }
                                    ),
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun <T>ReorderableCollectionItemScope.OrderListRow(
    item: OrderItem<T>,
    viewModel: OrderViewModel<T>,
    modifier: Modifier = Modifier,
) {
    val keyboardActionProvider = remember(viewModel, item) {
        viewModel.getItemKeyboardActionProvider(item)
    }
    Row(
        modifier.fillMaxWidth()
            .keyFocusable(
                FocusRole.LIST_ITEM,
                actionProvider = actionProvider(
                    keyActions = keyboardActionProvider.hierarchicalKeyboardActionProvider()
                ),
            )
            .padding(
                horizontal = Dimens.windowPadding,
                vertical = Dimens.listPaddingBig,
            ),
        horizontalArrangement = Dimens.horizontalArrangementBig,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (viewModel.showsAvatars) {
            if (item.icon != null) {
                Icon(
                    item.icon,
                    contentDescription = item.title.render(),
                    modifier = Modifier.size(Dimens.Inbox.avatar),
                    tint = MaterialTheme.colorScheme.onSurface,
                )
            } else {
                AvatarImage(
                    source = item.avatar,
                    size = Dimens.Inbox.avatar,
                    displayName = item.title.render(),
                    sessionId = item.sessionId ?: LocalSessionId.current,
                )
            }
        }
        Column(
            Modifier.weight(1f),
            verticalArrangement = Dimens.verticalArrangementSmall,
        ) {
            Text(
                item.title.render(),
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            item.description?.render()?.takeIf(String::isNotBlank)?.let {
                Text(
                    it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        if (ScPrefs.SHOW_DEV_INFOS.value()) {
            Column(
                Modifier.widthIn(max = 150.dp),
                horizontalAlignment = Alignment.End,
            ) {
                if (item.sourceOrderKey != null) {
                    Text(
                        item.sourceOrderKey,
                        color = MaterialTheme.scExposures.customEventHint,
                        style = MaterialTheme.typography.bodyMediumEmphasized,
                        maxLines = 1,
                        overflow = TextOverflow.StartEllipsis,
                    )
                }
                if (item.sessionId != null && item.sessionId.value != item.title.render() && item.sessionId.value != item.description?.render()) {
                    Text(
                        item.sessionId.value,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        style = MaterialTheme.typography.bodySmall,
                        maxLines = 1,
                        overflow = TextOverflow.MiddleEllipsis,
                    )
                }
            }
        }
        Icon(
            imageVector = Icons.Default.DragHandle,
            contentDescription = stringResource(Res.string.hint_drag_to_reorder),
            modifier = Modifier.minimumInteractiveComponentSize().draggableHandle(
                onDragStarted = {
                    viewModel.onDragStart()
                },
                onDragStopped = {
                    viewModel.onDragEnd()
                }
            ),
        )
    }
}
