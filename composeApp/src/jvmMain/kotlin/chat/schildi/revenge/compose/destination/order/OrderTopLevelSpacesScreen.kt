package chat.schildi.revenge.compose.destination.order

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.model.order.OrderTopLevelSpacesViewModel
import chat.schildi.revenge.viewModelKey
import shire.res.generated.resources.Res
import shire.res.generated.resources.empty_screen_placeholder_spaces

@Composable
fun OrderTopLevelSpacesScreen(
    destination: Destination.OrderTopLevelSpaces,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
) {
    val viewModel: OrderTopLevelSpacesViewModel = viewModel(
        key = viewModelKey(destination, allowShare = true),
        factory = viewModelFactory { initializer { OrderTopLevelSpacesViewModel() } }
    )
    OrderScreen(
        viewModel = viewModel,
        title = destination.title.render(),
        emptyTitle = Res.string.empty_screen_placeholder_spaces.toStringHolder(),
        emptyIcon = rememberVectorPainter(Icons.Filled.Home),
        modifier = modifier,
        contentModifier = contentModifier,
    )
}
