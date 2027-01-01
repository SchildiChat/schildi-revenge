package chat.schildi.revenge.compose.destination.space

import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import chat.schildi.revenge.Destination
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.LocalDestinationState
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.actions.buildNavigationActionProvider
import chat.schildi.revenge.actions.currentActionContext
import chat.schildi.revenge.actions.hierarchicalKeyboardActionProvider
import chat.schildi.revenge.actions.plainTextCopyAction
import chat.schildi.revenge.compose.components.DiscoverableRoomRow
import chat.schildi.revenge.compose.components.WithTrackedAction
import chat.schildi.revenge.compose.focus.keyFocusable
import chat.schildi.revenge.compose.focus.rememberFocusId
import chat.schildi.revenge.model.PendingAction
import chat.schildi.revenge.model.SpaceDiscoveryViewModel
import io.element.android.libraries.matrix.api.room.CurrentUserMembership
import io.element.android.libraries.matrix.api.spaces.SpaceRoom
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.action_join
import shire.res.generated.resources.room_type_space

@Composable
fun SpaceDiscoveryRow(
    viewModel: SpaceDiscoveryViewModel,
    room: SpaceRoom,
    modifier: Modifier = Modifier,
) {
    val focusId = rememberFocusId()
    val isJoined = room.state == CurrentUserMembership.JOINED
    val isInvite = room.state == CurrentUserMembership.INVITED
    val roomActionProvider = remember(viewModel, room) {
        viewModel.getKeyboardActionProviderForRoom(
            viewModel.sessionId,
            room.roomId,
            isInvite,
            isJoined,
            room.canonicalAlias,
            room.via,
        )
    }
    DiscoverableRoomRow(
        displayName = room.displayName,
        avatarUrl = room.avatarUrl,
        description = buildAnnotatedString {
            if (room.isSpace) {
                val spaceText = stringResource(Res.string.room_type_space)
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold)) {
                    append(spaceText)
                    if (!room.topic.isNullOrBlank()) {
                        append(": ")
                    }
                }
            }
            if (!room.topic.isNullOrBlank()) {
                append(room.topic?.trim())
            }
        }.takeIf { it.isNotEmpty() },
        focusId = focusId,
        actionProvider = buildNavigationActionProvider(
            keyActions = roomActionProvider.hierarchicalKeyboardActionProvider(),
            copyActions = plainTextCopyAction { room.displayName },
            preferNewWindow = true,
        ) {
            if (room.isSpace && isJoined) {
                Destination.SpaceDiscovery(
                    viewModel.sessionId,
                    room.roomId,
                )
            } else {
                Destination.Conversation(
                    viewModel.sessionId,
                    room.roomId,
                    alias = room.canonicalAlias,
                    joinServerNames = room.via,
                    preferOpenAtUnread = if (isJoined) null else false,
                )
            }
        },
        modifier = modifier,
        trailingContent = {
            if (!isJoined) {
                val actionContext = currentActionContext()
                val destinationStateHolder = LocalDestinationState.current
                fun join(): Boolean {
                    val result = viewModel.joinRoom(actionContext, room)
                    if (result is ActionResult.Success) {
                        destinationStateHolder?.navigate(
                            Destination.Conversation(
                                viewModel.sessionId,
                                room.roomId,
                                alias = room.canonicalAlias,
                                joinServerNames = room.via,
                                preferOpenAtUnread = false,
                            )
                        )
                    }
                    return result is ActionResult.Actioned
                }
                WithTrackedAction(PendingAction.RoomJoin(viewModel.sessionId, room.roomId)) { enabled ->
                    Button(
                        modifier = Modifier
                            .padding(start = Dimens.horizontalItemPadding)
                            .keyFocusable(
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
        },
    )
}
