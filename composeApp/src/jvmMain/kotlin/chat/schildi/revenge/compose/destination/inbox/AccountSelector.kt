package chat.schildi.revenge.compose.destination.inbox

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircleOutline
import androidx.compose.material.icons.filled.CloudOff
import androidx.compose.material.icons.filled.DeveloperBoard
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.NotificationsOff
import androidx.compose.material.icons.filled.Stop
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.unit.dp
import chat.schildi.lib.preferences.ScPrefs
import chat.schildi.revenge.preferences.value
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.actions.plainTextCopyActionWithUserId
import chat.schildi.revenge.compose.components.AvatarImage
import chat.schildi.revenge.compose.components.ContextMenuActionEntry
import chat.schildi.revenge.compose.components.ContextMenuDecoration
import chat.schildi.revenge.compose.components.WithContextMenu
import chat.schildi.revenge.compose.components.WithTooltip
import chat.schildi.revenge.compose.focus.keyFocusable
import chat.schildi.revenge.compose.focus.rememberFocusId
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.config.keybindings.DestinationEnum
import chat.schildi.revenge.model.ActiveInboxAccount
import chat.schildi.revenge.model.FailedInboxAccount
import chat.schildi.revenge.model.InboxAccount
import chat.schildi.revenge.model.InboxViewModel
import chat.schildi.revenge.model.spaces.SpaceAggregationDataSource
import chat.schildi.theme.scExposures
import io.element.android.libraries.matrix.api.core.SessionId
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.roomlist.RoomListService
import io.element.android.libraries.matrix.api.sync.SyncState
import kotlinx.collections.immutable.ImmutableList
import kotlinx.collections.immutable.ImmutableMap
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import org.jetbrains.compose.resources.painterResource
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_context_account_hide
import shire.res.generated.resources.action_context_account_select
import shire.res.generated.resources.action_mute
import shire.res.generated.resources.action_reorder_accounts
import shire.res.generated.resources.dev_tools_title
import shire.res.generated.resources.hint_sync_state_error
import shire.res.generated.resources.hint_sync_state_idle
import shire.res.generated.resources.hint_sync_state_offline
import shire.res.generated.resources.hint_sync_state_running
import shire.res.generated.resources.hint_sync_state_terminated
import shire.res.generated.resources.verification_status_not_verified
import shire.res.generated.resources.verified_off_24px
import kotlin.math.max

@Composable
fun AccountSelectorRow(
    viewModel: InboxViewModel,
    accounts: ImmutableList<InboxAccount>,
    unreadCounts: ImmutableMap<SessionId, SpaceAggregationDataSource.SpaceUnreadCounts>,
    modifier: Modifier = Modifier,
    allowHideMultiAccountSelector: Boolean = ScPrefs.HIDE_ACCOUNT_SELECTOR.value(),
) {
    val shouldHideSelectorRow = (allowHideMultiAccountSelector || accounts.size == 1) &&
            accounts.all { it.canHideSelector }
    AnimatedVisibility(
        visible = !shouldHideSelectorRow,
        enter = fadeIn(Dimens.tween()) + scaleIn(Dimens.tween()) + expandVertically(Dimens.tween()),
        exit = fadeOut(Dimens.tween()) + scaleOut(Dimens.tween()) + shrinkVertically(Dimens.tween()),
    ) {
        LazyRow(
            modifier,
            horizontalArrangement = Dimens.horizontalArrangement,
            contentPadding = PaddingValues(horizontal = Dimens.windowPadding),
        ) {
            items(accounts) { account ->
                AccountButton(
                    viewModel,
                    account,
                    unreadCounts[account.sessionId],
                    multiAccount = accounts.size > 1,
                )
            }
        }
    }
}

@Composable
fun AccountButton(
    viewModel: InboxViewModel,
    account: InboxAccount,
    unreadCounts: SpaceAggregationDataSource.SpaceUnreadCounts?,
    multiAccount: Boolean,
    modifier: Modifier = Modifier,
) {
    val outlineColor = animateColorAsState(
        if (account.isSelected)
            MaterialTheme.scExposures.accentColor
        else
            Color.Transparent
    ).value
    val backgroundColor = animateColorAsState(
        if (account.isCurrentlyVisible)
            MaterialTheme.scExposures.bubbleBgIncoming // TODO
        else
            MaterialTheme.colorScheme.surfaceDim
    ).value
    WithTooltip(account.sessionId.value, hoverOnly = true) {
        val focusId = rememberFocusId()
        WithContextMenu(
            focusId,
            listOfNotNull(
                ContextMenuActionEntry(
                    Res.string.action_context_account_select.toStringHolder(),
                    rememberVectorPainter(Icons.Default.Visibility),
                    Action.Inbox.SetAccountSelected,
                    persistentListOf(account.sessionId.value, (!account.isSelected).toString()),
                    keyboardShortcut = Key.S,
                    decoration = ContextMenuDecoration.Toggle(account.isSelected),
                    autoCloseMenu = false,
                ).takeIf { account is ActiveInboxAccount },
                ContextMenuActionEntry(
                    Res.string.action_context_account_hide.toStringHolder(),
                    rememberVectorPainter(Icons.Default.VisibilityOff),
                    Action.Inbox.SetAccountHidden,
                    persistentListOf(account.sessionId.value, (!account.isHidden).toString()),
                    decoration = ContextMenuDecoration.Toggle(account.isHidden && !account.isSelected),
                    keyboardShortcut = Key.H,
                    enabled = !account.isSelected,
                    autoCloseMenu = false,
                ).takeIf { account is ActiveInboxAccount },
                ContextMenuActionEntry(
                    Res.string.action_mute.toStringHolder(),
                    rememberVectorPainter(Icons.Default.NotificationsOff),
                    Action.Inbox.SetAccountMuted,
                    persistentListOf(account.sessionId.value, (!account.isMuted).toString()),
                    decoration = ContextMenuDecoration.Toggle(account.isMuted),
                    keyboardShortcut = Key.M,
                    autoCloseMenu = false,
                ),
                ContextMenuActionEntry(
                    Res.string.action_reorder_accounts.toStringHolder(),
                    rememberVectorPainter(Icons.Default.SwapVert),
                    Action.Navigation.NavigateAuto,
                    persistentListOf(DestinationEnum.OrderAccounts.destName),
                    keyboardShortcut = Key.R,
                ).takeIf { multiAccount },
                ContextMenuActionEntry(
                    Res.string.verification_status_not_verified.toStringHolder(),
                    painterResource(Res.drawable.verified_off_24px),
                    Action.Navigation.NavigateAuto,
                    persistentListOf(DestinationEnum.AccountManagement.destName),
                    keyboardShortcut = Key.V,
                    critical = true,
                ).takeIf { account is ActiveInboxAccount && account.sessionVerifiedStatus?.isVerified() != true },
                ContextMenuActionEntry(
                    Res.string.dev_tools_title.toStringHolder(),
                    rememberVectorPainter(Icons.Default.DeveloperBoard),
                    Action.Navigation.NavigateAuto,
                    persistentListOf(
                        DestinationEnum.AccountDevTools.destName,
                        account.sessionId.value,
                    ),
                    keyboardShortcut = Key.D,
                ).takeIf { account is ActiveInboxAccount && ScPrefs.DEV_QUICK_OPTIONS.value() },
            ).toPersistentList(),
        ) { openContextMenu ->
            val shape = RoundedCornerShape(50)
            Row(
                modifier
                    .keyFocusable(
                        id = focusId,
                        actionProvider = actionProvider(
                            primaryAction = when (account) {
                                is ActiveInboxAccount -> InteractionAction.Invoke {
                                    viewModel.setAccountExclusivelySelected(account.sessionId, !account.isSelected)
                                    true
                                }
                                is FailedInboxAccount -> InteractionAction.Navigate {
                                    Destination.AccountManagement
                                }
                            },
                            secondaryAction = openContextMenu,
                            copyActions = plainTextCopyActionWithUserId(account.sessionId) { account.displayName },
                        ),
                        shape = shape,
                    )
                    .background(backgroundColor, shape)
                    .border(1.dp, outlineColor, shape)
                    .padding(8.dp),
                horizontalArrangement = Dimens.horizontalArrangement,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // Only care about actual notifications here, not silent unread.
                // If the account is muted, render notifications as "silent" unread.
                val renderedUnreadCounts = unreadCounts?.let {
                    if (!account.isMuted) {
                        it.copy(
                            unreadChats = 0,
                            unreadMessages = 0,
                        )
                    } else if (ScPrefs.RENDER_SILENT_UNREAD.value()) {
                        it.copy(
                            mentionedChats = 0,
                            mentionedMessages = 0,
                            notifiedChats = 0,
                            notifiedMessages = 0,
                            unreadChats = max(it.notifiedChats, it.mentionedChats),
                            unreadMessages = max(it.notifiedMessages, it.mentionedMessages),
                        )
                    } else {
                        null
                    }
                }
                SpaceUnreadCountBox(renderedUnreadCounts, 4.dp) {
                    AvatarImage(
                        source = account.avatarUrl?.let { MediaSource(it) },
                        size = 24.dp,
                        sessionId = account.sessionId,
                        shape = Dimens.ownAccountAvatarShape,
                        displayName = account.displayName ?: account.sessionId.value,
                        contentDescription = account.sessionId.value,
                    )
                }
                val icon = if (account.isHidden && !account.isSelected)
                    Icons.Default.VisibilityOff
                else when (account.syncState) {
                    SyncState.Error -> Icons.Default.Error
                    SyncState.Idle -> Icons.Default.CheckCircleOutline
                    SyncState.Running -> Icons.Default.Sync
                    SyncState.Terminated -> Icons.Default.Stop
                    SyncState.Offline -> Icons.Default.CloudOff
                }
                AnimatedContent(icon) { icon ->
                    val hint = when (account.syncState) {
                        SyncState.Error -> stringResource(Res.string.hint_sync_state_error)
                        SyncState.Idle -> stringResource(Res.string.hint_sync_state_idle)
                        SyncState.Running -> stringResource(Res.string.hint_sync_state_running)
                        SyncState.Terminated -> stringResource(Res.string.hint_sync_state_terminated)
                        SyncState.Offline -> stringResource(Res.string.hint_sync_state_offline)
                    }
                    val renderAsError = when (account.syncState) {
                        SyncState.Terminated,
                        SyncState.Offline,
                        SyncState.Error -> !account.shouldHideErrors

                        else -> false
                    }
                    Icon(
                        icon,
                        hint,
                        Modifier.size(16.dp),
                        tint = if (renderAsError)
                            MaterialTheme.colorScheme.error
                        else
                            MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                if (ScPrefs.SHOW_DEV_INFOS.value()) {
                    val roomListState = when (account.roomListState) {
                        RoomListService.State.Error -> stringResource(Res.string.hint_sync_state_error)
                        RoomListService.State.Idle -> stringResource(Res.string.hint_sync_state_idle)
                        RoomListService.State.Running -> stringResource(Res.string.hint_sync_state_running)
                        RoomListService.State.Terminated -> stringResource(Res.string.hint_sync_state_terminated)
                    }
                    val roomListStateIcon = when (account.roomListState) {
                        RoomListService.State.Error -> Icons.Default.Error
                        RoomListService.State.Idle -> Icons.Default.CheckCircleOutline
                        RoomListService.State.Running -> Icons.Default.Sync
                        RoomListService.State.Terminated -> Icons.Default.Stop
                    }
                    Icon(
                        roomListStateIcon,
                        roomListState,
                        Modifier.size(16.dp),
                        tint = if (account.roomListState is RoomListService.State.Running ||
                            account.roomListState is RoomListService.State.Idle ||
                            account.shouldHideErrors)
                            MaterialTheme.colorScheme.onSurfaceVariant
                        else
                            MaterialTheme.colorScheme.error,
                    )
                }
                if (account.sessionVerifiedStatus?.isVerified() != true && !account.shouldHideErrors) {
                    Icon(
                        painterResource(Res.drawable.verified_off_24px),
                        stringResource(Res.string.verification_status_not_verified),
                        Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.error,
                    )
                }
            }
        }
    }
}
