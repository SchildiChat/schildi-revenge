package chat.schildi.revenge.compose.destination.order

import chat.schildi.revenge.actions.ActionContext
import chat.schildi.revenge.actions.ActionResult
import chat.schildi.revenge.actions.KeyboardActionProvider
import chat.schildi.revenge.actions.execute
import chat.schildi.revenge.actions.orActionInapplicable
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.config.keybindings.KeyTrigger

class OrderActionProvider(
    private val move: (ActionContext, Int) -> Boolean,
) : KeyboardActionProvider<Action.OrderEditable> {
    override fun getPossibleActions() = Action.OrderEditable.entries.toSet()
    override fun ensureActionType(action: Action) = action as? Action.OrderEditable

    override fun handleNavigationModeEvent(context: ActionContext, key: KeyTrigger): ActionResult {
        val keyConfig = context.keybindingConfig ?: return ActionResult.NoMatch
        return keyConfig.orderEditable.execute(context, key, ::handleAction)
    }

    override fun handleAction(
        context: ActionContext,
        action: Action.OrderEditable,
        args: List<String>,
    ): ActionResult {
        return when (action) {
            Action.OrderEditable.MoveUp -> {
                val distance = args.firstOrNull()?.toIntOrNull() ?: 1
                move(context, -distance).orActionInapplicable()
            }
            Action.OrderEditable.MoveDown -> {
                val distance = args.firstOrNull()?.toIntOrNull() ?: 1
                move(context, distance).orActionInapplicable()
            }
        }
    }
}
