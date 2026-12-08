package chat.schildi.revenge.compose.destination.order

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AccountCircle
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import chat.schildi.resources.toStringHolder
import chat.schildi.revenge.Destination
import chat.schildi.revenge.model.order.AccountOrderViewModel
import chat.schildi.revenge.viewModelKey
import shire.res.generated.resources.Res
import shire.res.generated.resources.empty_screen_placeholder_accounts

@Composable
fun OrderAccountsScreen(
    destination: Destination.OrderAccounts,
    modifier: Modifier = Modifier,
    contentModifier: Modifier = Modifier,
) {
    val viewModel: AccountOrderViewModel = viewModel(
        key = viewModelKey(destination, allowShare = true),
        factory = viewModelFactory { initializer { AccountOrderViewModel() } }
    )
    OrderScreen(
        viewModel = viewModel,
        title = destination.title.render(),
        emptyTitle = Res.string.empty_screen_placeholder_accounts.toStringHolder(),
        emptyIcon = rememberVectorPainter(Icons.Default.AccountCircle),
        modifier = modifier,
        contentModifier = contentModifier,
    )
}
