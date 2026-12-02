package chat.schildi.revenge.compose.focus

import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.focusable
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.input.InputMode
import androidx.compose.ui.input.pointer.PointerType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalInputModeManager
import androidx.compose.ui.unit.dp
import chat.schildi.revenge.DestinationStateHolder
import chat.schildi.revenge.LocalDestinationState
import chat.schildi.revenge.actions.ActionProvider
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.FocusState
import chat.schildi.revenge.actions.KeyboardActionHandler
import chat.schildi.revenge.actions.LocalKeyboardActionHandler
import chat.schildi.revenge.actions.actionProvider
import chat.schildi.revenge.compose.components.ifNotNull
import chat.schildi.revenge.compose.components.thenIf
import chat.schildi.theme.scExposures
import kotlin.uuid.Uuid

@Composable
fun Modifier.windowFocusContainer(): Modifier {
    val keyHandler = LocalKeyboardActionHandler.current
    return pointerInput(keyHandler) {
        awaitPointerEventScope {
            var lastPos: Offset? = null
            while (true) {
                val event = awaitPointerEvent()
                val pointer = event.changes.firstOrNull() ?: continue
                if (pointer.position != lastPos) {
                    keyHandler.handlePointer(pointer.position, event.type, pointer.type)
                    lastPos = pointer.position
                }
            }
        }
    }
}

@Composable
internal fun Modifier.keyFocusableContainer(
    id: Uuid,
    parent: FocusParent?,
    role: FocusRole = FocusRole.CONTAINER,
    shape: Shape = RectangleShape,
): Modifier {
    val keyHandler = LocalKeyboardActionHandler.current
    val focusRequester = remember(keyHandler, id) { FakeFocusRequester(keyHandler, id, role) }
    return this.keyFocusableCommon(role = role, id = id, parent = parent, focusRequester = focusRequester)
        .let {
            if (role == FocusRole.DESTINATION_ROOT_CONTAINER) {
                it
            } else {
                it.focusableItemBackground(false, id, keyHandler, shape)
            }
        }
}

fun FocusRole.allowsFocusable() = when (this) {
    FocusRole.LIST_ITEM,
    FocusRole.LIST_ITEM_EDITABLE_SINGLE_LINE,
    FocusRole.LIST_ITEM_EDITABLE_MULTI_LINE,
    FocusRole.AUX_ITEM,
    FocusRole.AUX_ITEM_EDITABLE_SINGLE_LINE,
    FocusRole.AUX_ITEM_EDITABLE_MULTI_LINE,
    FocusRole.NESTED_AUX_ITEM,
    FocusRole.CONTAINER_ITEM,
    FocusRole.DESTINATION_ROOT_CONTAINER,
    FocusRole.NESTING_DESTINATION_ROOT_CONTAINER,
    FocusRole.CONTAINER -> true
    FocusRole.SHADOW_ITEM,
    FocusRole.CONTEXT_MENU_ENTRY_WITH_SUBMENU,
    FocusRole.TEXT_FIELD_SINGLE_LINE,
    FocusRole.TEXT_FIELD_MULTI_LINE,
    FocusRole.MESSAGE_COMPOSER,
    FocusRole.COMMAND_BAR,
    FocusRole.SEARCH_BAR -> false
}

fun FocusRole.preferFocusChildren() = when (this) {
    FocusRole.DESTINATION_ROOT_CONTAINER,
    FocusRole.NESTING_DESTINATION_ROOT_CONTAINER,
    FocusRole.CONTAINER -> true
    FocusRole.SHADOW_ITEM,
    FocusRole.CONTEXT_MENU_ENTRY_WITH_SUBMENU,
    FocusRole.CONTAINER_ITEM,
    FocusRole.LIST_ITEM,
    FocusRole.LIST_ITEM_EDITABLE_SINGLE_LINE,
    FocusRole.LIST_ITEM_EDITABLE_MULTI_LINE,
    FocusRole.AUX_ITEM,
    FocusRole.AUX_ITEM_EDITABLE_SINGLE_LINE,
    FocusRole.AUX_ITEM_EDITABLE_MULTI_LINE,
    FocusRole.NESTED_AUX_ITEM,
    FocusRole.TEXT_FIELD_SINGLE_LINE,
    FocusRole.TEXT_FIELD_MULTI_LINE,
    FocusRole.MESSAGE_COMPOSER,
    FocusRole.COMMAND_BAR,
    FocusRole.SEARCH_BAR -> false
}

@Composable
fun rememberFocusId(): Uuid = remember { Uuid.random() }

@Composable
fun Modifier.keyFocusable(
    role: FocusRole = FocusRole.AUX_ITEM,
    id: Uuid = rememberFocusId(),
    actionProvider: ActionProvider = actionProvider(),
    focusRequester: FocusRequester = remember { FocusRequester() },
    enableClicks: Boolean = true,
    addClickListener: Boolean = true,
    addMouseFocusable: Boolean = role.allowsFocusable() && actionProvider.primaryAction == null,
    highlight: Boolean = false,
    shape: Shape = RectangleShape,
    resolveBorderColor: @Composable FocusHighlightType.() -> Color = FocusHighlightType::resolveFocusableBorderColor,
): Modifier {
    val keyHandler = LocalKeyboardActionHandler.current
    val destinationState = LocalDestinationState.current
    val clickIndication = if (actionProvider.primaryAction != null) LocalIndication.current else null
    if (role.shouldAutoRequestFocus()) {
        LaunchedEffect(Unit) {
            focusRequester.requestFocus()
        }
    }
    return focusRequester(focusRequester)
        .onFocusChanged {
            keyHandler.onFocusChanged(id, it, role)
        }
        .thenIf(addMouseFocusable) {
            focusable()
        }
        .thenIf(shape != RectangleShape) {
            clip(shape)
        }
        .ifNotNull(actionProvider.secondaryAction, addClickListener) { action ->
            combinedClickable(
                interactionSource = null,
                indication = clickIndication,
                enabled = enableClicks,
                onLongClick = {
                    keyHandler.executeAction(action, destinationState)
                },
            ) {
                actionProvider.primaryAction?.let {
                    keyHandler.executeAction(it, destinationState)
                }
            }
        }
        .ifNotNull(actionProvider.primaryAction, addClickListener && actionProvider.secondaryAction == null) { action ->
            clickable(enabled = enableClicks) {
                keyHandler.executeAction(action, destinationState)
            }
        }
        .ifNotNull(actionProvider.secondaryAction, addClickListener) { action ->
            platformPointerClick(enabled = enableClicks, button = PlatformPointerButton.Secondary) {
                keyHandler.executeAction(action, destinationState)
            }
        }
        .ifNotNull(actionProvider.tertiaryAction, addClickListener) { action ->
            platformPointerClick(enabled = enableClicks, button = PlatformPointerButton.Tertiary) {
                keyHandler.executeAction(action, destinationState)
            }
        }
        .keyFocusableCommon(
            role = role,
            keyHandler = keyHandler,
            id = id,
            destinationState = destinationState,
            actionProvider = actionProvider,
            focusRequester = remember(focusRequester) { FocusRequesterWrapper(focusRequester) },
        ).focusableItemBackground(highlight, id, keyHandler, shape, resolveBorderColor)
}

@Composable
private fun Modifier.focusableItemBackground(
    customHighlight: Boolean,
    id: Uuid,
    keyHandler: KeyboardActionHandler,
    shape: Shape = RectangleShape,
    resolveBorderColor: @Composable FocusHighlightType.() -> Color = FocusHighlightType::resolveFocusableBorderColor,
): Modifier {
    val state = keyHandler.currentFocusState.collectAsState().value
    val focusType = when {
        customHighlight -> FocusHighlightType.CustomHighlight
        state.commandFocus == id -> FocusHighlightType.CommandFocus
        !state.windowFocused -> FocusHighlightType.None
        state.keyboardFocus == id -> FocusHighlightType.KeyboardFocus
        else -> FocusHighlightType.None
    }
    return border(
        1.dp,
        resolveBorderColor(focusType),
        shape,
    )
}

enum class FocusHighlightType {
    CustomHighlight,
    CommandFocus,
    KeyboardFocus,
    None;

    @Composable
    fun resolveFocusableBorderColor(
        customHighlight: Color = MaterialTheme.scExposures.accentColor,
        command: Color = MaterialTheme.scExposures.commandHint,
        keyboard: Color = MaterialTheme.colorScheme.onSurfaceVariant,
        none: Color = Color.Transparent
    ) = when (this) {
        CustomHighlight -> customHighlight
        CommandFocus -> command
        KeyboardFocus -> keyboard
        None -> none
    }
}


@Composable
private fun Modifier.keyFocusableCommon(
    role: FocusRole,
    focusRequester: AbstractFocusRequester,
    keyHandler: KeyboardActionHandler = LocalKeyboardActionHandler.current,
    id: Uuid = rememberFocusId(),
    destinationState: DestinationStateHolder? = LocalDestinationState.current,
    actionProvider: ActionProvider? = actionProvider(),
    parent: FocusParent? = LocalFocusParent.current,
): Modifier {
    var cached by remember { mutableStateOf<LayoutCoordinates?>(null) }
    DisposableEffect(id) {
        cached?.let { coordinates ->
            keyHandler.registerFocusTarget(
                id,
                parent,
                coordinates,
                focusRequester,
                destinationState,
                actionProvider,
                role,
            )
        }
        onDispose {
            keyHandler.unregisterFocusTarget(id)
        }
    }
    return onGloballyPositioned { coordinates ->
        cached = coordinates
        keyHandler.registerFocusTarget(
            id,
            parent,
            coordinates,
            focusRequester,
            destinationState,
            actionProvider,
            role,
        )
    }
}

@Composable
fun FocusRole.shouldAutoRequestFocus(): Boolean {
    if (!autoRequestFocus) return false
    if (this == FocusRole.MESSAGE_COMPOSER) {
        // LocalInputModeManager thinks everything that's not a keypress is "touch", so do our own pointer tracking
        val isTouch = LocalKeyboardActionHandler.current.lastPointerType.collectAsState().value?.let {
            it == PointerType.Touch
        } ?: (LocalInputModeManager.current.inputMode == InputMode.Touch)
        return !isTouch
    }
    return true
}
