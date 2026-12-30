package chat.schildi.revenge.compose.destination.conversation

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraintsScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Button
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import chat.schildi.revenge.Destination
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.actions.LocalKeyboardActionProvider
import chat.schildi.revenge.actions.LocalListActionProvider
import chat.schildi.revenge.actions.LocalRoomContextSuggestionsProvider
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.actions.buildNavigationActionProvider
import chat.schildi.revenge.actions.currentActionContext
import chat.schildi.revenge.actions.hierarchicalKeyboardActionProvider
import chat.schildi.revenge.actions.plainTextCopyAction
import chat.schildi.revenge.actions.plainTextCopyActionWithMxcUrl
import chat.schildi.revenge.actions.plainTextCopyActionWithUserId
import chat.schildi.revenge.actions.rememberListActions
import chat.schildi.revenge.compose.components.AvatarImage
import chat.schildi.revenge.compose.components.WithTrackedAction
import chat.schildi.revenge.compose.focus.FocusContainer
import chat.schildi.revenge.compose.focus.keyFocusable
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.model.PendingAction
import chat.schildi.revenge.model.conversation.RoomPreviewViewModel
import io.element.android.libraries.matrix.api.media.MediaSource
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.room.RoomInfo
import io.element.android.libraries.matrix.api.room.RoomType
import io.element.android.libraries.matrix.api.room.preview.RoomPreviewInfo
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_join
import shire.res.generated.resources.action_reject_invite
import shire.res.generated.resources.hint_room_via
import shire.res.generated.resources.message_placeholder_invite_by
import shire.res.generated.resources.message_placeholder_invite_by_disambiguated
import shire.res.generated.resources.room_preview_failed
import shire.res.generated.resources.room_preview_membership_banned
import shire.res.generated.resources.room_preview_membership_invited
import shire.res.generated.resources.room_preview_membership_joined
import shire.res.generated.resources.room_preview_membership_knocked
import shire.res.generated.resources.room_preview_membership_left
import shire.res.generated.resources.room_type_space

@Composable
fun BoxWithConstraintsScope.RoomPreviewScreen(
    roomInfo: RoomInfo?,
    roomPreview: RoomPreviewInfo?,
    viewModel: RoomPreviewViewModel,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
) {
    val listState = rememberLazyListState()
    val listAction = rememberListActions(listState)

    val avatarUrl = roomInfo?.avatarUrl ?: roomPreview?.avatarUrl
    val roomName = roomInfo?.name ?: roomPreview?.name
    val privateRoomName = roomInfo?.privateRoomName
    val currentUserMembership = roomInfo?.currentUserMembership ?: roomPreview?.membership
    val inviter = roomInfo?.inviter
    val roomType = roomPreview?.roomType

    val inviterMutualRoomsInfo = viewModel.inviterMutualRoomsProvider?.mutualRooms?.collectAsState(null)?.value
    val inviterMutualRoomsPreview = viewModel.inviterMutualRoomsProvider?.mutualRoomsPreview?.collectAsState()?.value
    val expandInviterMutualRoomPreviews = remember { mutableStateOf(false) }

    FocusContainer(
        LocalListActionProvider provides listAction,
        LocalRoomContextSuggestionsProvider provides viewModel.roomContextSuggestionsProvider,
        LocalKeyboardActionProvider provides viewModel.roomActionProvider.hierarchicalKeyboardActionProvider(),
        role = FocusRole.DESTINATION_ROOT_CONTAINER,
        modifier = modifier.fillMaxSize(),
    ) {
        Column(contentModifier.fillMaxSize()) {
            ConversationTopNavigation(
                viewModel,
                hasTimeline = false,
                compact = this@RoomPreviewScreen.maxWidth < Dimens.compactActionBarThreshold,
            )
            Box(
                Modifier.fillMaxWidth().padding(Dimens.windowPadding).weight(1f),
                contentAlignment = Alignment.Center,
            ) {
                LazyColumn(
                    state = listState,
                    verticalArrangement = Dimens.verticalArrangement,
                ) {
                    if (roomInfo == null && roomPreview == null) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    stringResource(Res.string.room_preview_failed),
                                    color = MaterialTheme.colorScheme.onSurface,
                                    style = MaterialTheme.typography.headlineMedium,
                                    modifier = Modifier.padding(horizontal = Dimens.horizontalItemPadding).keyFocusable(
                                        role = FocusRole.LIST_ITEM,
                                    ),
                                )
                            }
                        }
                    } else {
                        item {
                            Box(
                                Modifier.fillMaxWidth().keyFocusable(
                                    role = FocusRole.LIST_ITEM,
                                    actionProvider = actionProvider(
                                        copyActions = plainTextCopyActionWithMxcUrl(avatarUrl),
                                    )
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                AvatarImage(
                                    source = avatarUrl?.let { MediaSource(it) },
                                    size = 128.dp,
                                    displayName = roomName ?: viewModel.roomId.value,
                                    modifier = Modifier.keyFocusable(
                                        role = FocusRole.NESTED_AUX_ITEM,
                                        actionProvider = actionProvider(
                                            copyActions = plainTextCopyActionWithMxcUrl(avatarUrl),
                                        )
                                    ),
                                    allowAnimated = true,
                                )
                            }
                        }
                    }
                    if (roomName != null || privateRoomName != null) {
                        val text = buildString {
                            append(privateRoomName ?: roomName)
                            if (roomName != null && privateRoomName != null && roomName != privateRoomName) {
                                append(" (")
                                append(roomName)
                                append(")")
                            }
                        }
                        item {
                            Row(
                                Modifier.fillMaxWidth().keyFocusable(
                                    role = FocusRole.LIST_ITEM,
                                    actionProvider = actionProvider(
                                        copyActions = plainTextCopyAction { text },
                                    )
                                ),
                                horizontalArrangement = Arrangement.spacedBy(
                                    Dimens.horizontalItemPadding,
                                    Alignment.CenterHorizontally,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SelectionContainer {
                                    Text(
                                        text,
                                        color = MaterialTheme.colorScheme.onSurface,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                            }
                        }
                    }
                    if (viewModel.alias != null) {
                        item {
                            Row(
                                Modifier.fillMaxWidth().keyFocusable(
                                    role = FocusRole.LIST_ITEM,
                                    actionProvider = actionProvider(
                                        copyActions = plainTextCopyAction { viewModel.alias?.value },
                                    )
                                ),
                                horizontalArrangement = Arrangement.spacedBy(
                                    Dimens.horizontalItemPadding,
                                    Alignment.CenterHorizontally,
                                ),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                SelectionContainer {
                                    Text(
                                        viewModel.alias?.value ?: "",
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium,
                                    )
                                }
                            }
                        }
                    }
                    if (roomType != null && roomType != RoomType.Room) {
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                SelectionContainer {
                                    val text = when (roomType) {
                                        is RoomType.Other -> roomType.type
                                        RoomType.Space -> stringResource(Res.string.room_type_space)
                                    }
                                    Text(
                                        text,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyMedium,
                                        modifier = Modifier.padding(horizontal = Dimens.horizontalItemPadding).keyFocusable(
                                            role = FocusRole.LIST_ITEM,
                                            actionProvider = actionProvider(
                                                copyActions = plainTextCopyAction { text },
                                            ),
                                        ),
                                    )
                                }
                            }
                        }
                    }
                    if (currentUserMembership != null && (currentUserMembership != CurrentUserMembership.INVITED || inviter == null)) {
                        item {
                            val membershipText = when (currentUserMembership) {
                                CurrentUserMembership.INVITED -> stringResource(Res.string.room_preview_membership_invited)
                                CurrentUserMembership.JOINED -> stringResource(Res.string.room_preview_membership_joined)
                                CurrentUserMembership.LEFT -> stringResource(Res.string.room_preview_membership_left)
                                CurrentUserMembership.KNOCKED -> stringResource(Res.string.room_preview_membership_knocked)
                                CurrentUserMembership.BANNED -> stringResource(Res.string.room_preview_membership_banned)
                            }
                            Box(
                                Modifier.fillMaxWidth().keyFocusable(
                                    role = FocusRole.LIST_ITEM,
                                    actionProvider = actionProvider(
                                        copyActions = plainTextCopyAction { membershipText },
                                    )
                                ),
                                contentAlignment = Alignment.Center,
                            ) {
                                SelectionContainer {
                                    Text(
                                        membershipText,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge,
                                    )
                                }
                            }
                        }
                    }
                    if (inviter != null) {
                        item {
                            val invitedBy = if (inviter.displayName != null) {
                                stringResource(Res.string.message_placeholder_invite_by_disambiguated, inviter.displayName ?: "", inviter.userId.value)
                            } else {
                                stringResource(Res.string.message_placeholder_invite_by, inviter.userId.value)
                            }
                            Row(
                                Modifier.fillMaxWidth().keyFocusable(
                                    role = FocusRole.LIST_ITEM,
                                    actionProvider = buildNavigationActionProvider(
                                        copyActions = plainTextCopyActionWithUserId(inviter.userId) { invitedBy },
                                    ) {
                                        Destination.UserDetails(viewModel.sessionId, inviter.userId, viewModel.roomId)
                                    }
                                ),
                                horizontalArrangement = Arrangement.spacedBy(Dimens.horizontalItemPadding, Alignment.CenterHorizontally),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                inviter.avatarUrl?.let { userAvatar ->
                                    AvatarImage(
                                        source = MediaSource(userAvatar),
                                        size = 24.dp,
                                        displayName = inviter.disambiguatedDisplayName,
                                        modifier = Modifier.keyFocusable(
                                            role = FocusRole.NESTED_AUX_ITEM,
                                            actionProvider = actionProvider(
                                                copyActions = plainTextCopyActionWithMxcUrl(userAvatar),
                                            )
                                        ),
                                        allowAnimated = true,
                                    )
                                }
                                Text(
                                    invitedBy,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    style = MaterialTheme.typography.bodyLarge,
                                )
                            }
                        }
                        if (inviterMutualRoomsInfo != null) {
                            item {
                                MutualRoomsExpandHeader(
                                    expandInviterMutualRoomPreviews,
                                    inviterMutualRoomsInfo,
                                    inviterMutualRoomsPreview,
                                    excludeDms = false,
                                    modifier = Modifier.fillMaxSize(),
                                )
                            }
                        }
                        if (expandInviterMutualRoomPreviews.value && inviterMutualRoomsPreview != null) {
                            items(inviterMutualRoomsPreview.combined, key = { "mutual_room_preview_${it.id}" }) { preview ->
                                MutualRoomsListItem(
                                    viewModel.sessionId,
                                    preview,
                                    Modifier.fillMaxWidth(),
                                )
                            }
                        }
                    }
                    item {
                        val actionContext = currentActionContext()
                        fun join(): Boolean {
                            val actioned = viewModel.roomActionProvider.handleAction(
                                actionContext,
                                Action.Room.Join,
                                emptyList(),
                            ) is ActionResult.Actioned
                            return actioned
                        }
                        Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                            WithTrackedAction(
                                PendingAction.RoomJoin(viewModel.sessionId, viewModel.roomId)
                            ) { enabled ->
                                Button(
                                    modifier = Modifier.keyFocusable(
                                        role = FocusRole.LIST_ITEM,
                                        actionProvider = actionProvider(
                                            primaryAction = if (enabled) InteractionAction.Invoke(::join) else null,
                                        ),
                                        addMouseFocusable = false,
                                        addClickListener = false,
                                    ),
                                    enabled = enabled,
                                    onClick = { join() },
                                ) {
                                    Text(stringResource(Res.string.action_join))
                                }
                            }
                        }
                    }
                    if (currentUserMembership == CurrentUserMembership.INVITED) {
                        item {
                            val actionContext = currentActionContext()
                            fun leave(): Boolean {
                                return viewModel.roomActionProvider.handleAction(
                                    actionContext,
                                    Action.Room.Leave,
                                    emptyList(),
                                ) is ActionResult.Actioned
                            }
                            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                                WithTrackedAction(PendingAction.RoomLeave(viewModel.sessionId, viewModel.roomId)) { enabled ->
                                    Button(
                                        modifier = Modifier.keyFocusable(
                                            role = FocusRole.LIST_ITEM,
                                            actionProvider = actionProvider(
                                                primaryAction = if (enabled) InteractionAction.Invoke(::leave) else null,
                                            ),
                                            addMouseFocusable = false,
                                            addClickListener = false,
                                        ),
                                        enabled = enabled,
                                        onClick = { leave() },
                                    ) {
                                        Text(stringResource(Res.string.action_reject_invite))
                                    }
                                }
                            }
                        }
                    }
                    viewModel.joinServerNames?.takeIf { it.isNotEmpty() }?.let { joinServerNames ->
                        item {
                            Box(
                                modifier = Modifier.fillMaxWidth(),
                                contentAlignment = Alignment.Center
                            ) {
                                SelectionContainer {
                                    Text(
                                        stringResource(Res.string.hint_room_via, joinServerNames.joinToString()),
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                        style = MaterialTheme.typography.bodyLarge,
                                        modifier = Modifier.padding(horizontal = Dimens.horizontalItemPadding).keyFocusable(
                                            role = FocusRole.LIST_ITEM,
                                            actionProvider = actionProvider(
                                                copyActions = plainTextCopyAction { joinServerNames.joinToString() },
                                            ),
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
}
