package chat.schildi.revenge.compose.destination.order

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.text.style.TextAlign
import androidx.lifecycle.viewmodel.compose.viewModel
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.UiState
import chat.schildi.revenge.model.order.OrderSpaceChildrenViewModel
import chat.schildi.revenge.viewModelKey
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.empty_screen_placeholder_spaces
import shire.res.generated.resources.hint_reordering_space
import shire.res.generated.resources.hint_reordering_space_as

@Composable
fun OrderSpaceChildrenScreen(
    destination: Destination.OrderSpaceChildren,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
) {
    val viewModel: OrderSpaceChildrenViewModel = viewModel(
        key = viewModelKey(destination),
        factory = OrderSpaceChildrenViewModel.factory(destination.sessionId, destination.roomId),
    )
    OrderScreen(
        viewModel = viewModel,
        title = destination.title.render(),
        emptyTitle = Res.string.empty_screen_placeholder_spaces.toStringHolder(),
        emptyIcon = rememberVectorPainter(Icons.Filled.Home),
        modifier = modifier,
        contentModifier = contentModifier,
    ) {
        Box(
            contentAlignment = Alignment.Center,
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = Dimens.windowPadding,
                vertical = Dimens.listPaddingSmall,
            )
        ) {
            val multiAccount = UiState.ownProfiles.collectAsState().value.size > 1
            val roomInfo = viewModel.roomSummary.collectAsState().value?.summary?.info
            Text(
                if (multiAccount) {
                    stringResource(
                        Res.string.hint_reordering_space_as,
                        roomInfo?.name ?: viewModel.roomId.value,
                        viewModel.sessionId,
                    )
                } else {
                    stringResource(
                        Res.string.hint_reordering_space,
                        roomInfo?.name ?: viewModel.roomId.value,
                    )
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
        }
    }
}
