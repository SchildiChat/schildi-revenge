package chat.schildi.revenge.compose.destination.settings

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Slider
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import chat.schildi.lib.preferences.AbstractScPref
import chat.schildi.revenge.preferences.LocalScPreferencesStore
import chat.schildi.lib.preferences.ScBoolPref
import chat.schildi.lib.preferences.ScFloatPref
import chat.schildi.lib.preferences.ScIntPref
import chat.schildi.lib.preferences.ScListPref
import chat.schildi.lib.preferences.ScPref
import chat.schildi.lib.preferences.ScPrefCategory
import chat.schildi.lib.preferences.ScPrefCollection
import chat.schildi.lib.preferences.ScPrefContainer
import chat.schildi.lib.preferences.ScPrefScreen
import chat.schildi.lib.preferences.ScStringListPref
import chat.schildi.lib.preferences.ScStringPref
import chat.schildi.lib.preferences.ScViewOnlyPref
import chat.schildi.revenge.preferences.value
import chat.schildi.revenge.Destination
import chat.schildi.revenge.Dimens
import chat.schildi.revenge.actions.FocusRole
import chat.schildi.revenge.actions.InteractionAction
import chat.schildi.revenge.compose.components.ContextMenuActionEntry
import chat.schildi.revenge.compose.components.ContextMenuDecoration
import chat.schildi.revenge.compose.components.WithContextMenu
import chat.schildi.revenge.compose.components.keyboardShortcutFromIndex
import chat.schildi.revenge.compose.focus.keyFocusable
import chat.schildi.revenge.compose.focus.rememberFocusId
import chat.schildi.revenge.config.keybindings.Action
import chat.schildi.revenge.database.revengeDatabase
import chat.schildi.revenge.preferences.enabledState
import chat.schildi.theme.scExposures
import co.touchlab.kermit.Logger
import io.element.android.libraries.matrix.api.core.SessionId
import kotlinx.collections.immutable.persistentListOf
import kotlinx.collections.immutable.toPersistentList
import kotlinx.coroutines.launch
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import shire.res.generated.resources.Res
import shire.res.generated.resources.pref_push_registrations_info_none
import shire.res.generated.resources.pref_push_registrations_info_summary
import shire.res.generated.resources.pref_push_registrations_info_usage
import kotlin.math.roundToInt
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.milliseconds
import kotlin.time.Duration.Companion.minutes

fun LazyListScope.renderPref(
    pref: AbstractScPref,
    isRenderedRoot: Boolean = true,
    isFirst: Boolean = true,
    renderPrefScreenInline: Boolean = false,
) {
    when (pref) {
        is ScPref<*> -> {
            item(key = pref.sKey) {
                pref.AutoRendered()
            }
        }
        is ScViewOnlyPref -> {
            item {
                if (pref.kind.withHeader) {
                    ScPrefCategoryHeader(
                        title = stringResource(pref.titleRes),
                        isFirst = isFirst,
                    )
                }
            }
            item(key = pref.kind.name) {
                pref.Rendered()
            }
        }
        is ScPrefContainer -> {
            if (!isRenderedRoot) {
                when (pref) {
                    is ScPrefCategory -> {
                        item {
                            ScPrefCategoryHeader(
                                title = stringResource(pref.titleRes),
                                isFirst = isFirst,
                            )
                        }
                    }
                    is ScPrefScreen -> {
                        item {
                            if (renderPrefScreenInline) {
                                ScPrefCategoryHeader(
                                    title = stringResource(pref.titleRes),
                                    isFirst = isFirst,
                                    color = MaterialTheme.scExposures.accentColor,
                                    style = MaterialTheme.typography.headlineMedium,
                                )
                            } else {
                                pref.Rendered()
                            }
                        }
                    }
                    is ScPrefCollection -> {}
                }
            }
            if (renderPrefScreenInline || isRenderedRoot || pref !is ScPrefScreen) {
                pref.prefs.forEachIndexed { index, childPref ->
                    renderPref(
                        childPref,
                        isFirst = index == 0,
                        isRenderedRoot = false,
                        renderPrefScreenInline = renderPrefScreenInline,
                    )
                }
            }
        }
    }
}

@Composable
fun <T>ScPref<T>.AutoRendered() {
    when (this) {
        is ScBoolPref -> Rendered()
        is ScFloatPref -> Rendered()
        is ScIntPref -> Rendered()
        is ScStringPref -> TODO()
        is ScStringListPref -> Rendered()
    }
}

@Composable
fun ScPrefScreen.Rendered() {
    val enabled = LocalScPreferencesStore.current.enabledState(this).value
    ScPrefLayout(
        title = stringResource(titleRes),
        secondaryText = summaryRes?.let { stringResource(it) },
        enabled = enabled,
        clickAction = {
            InteractionAction.Navigate {
                Destination.SettingsPane(sKey)
            }
        }
    )
}

@Composable
private fun <T>ScPref<T>.persistSettingValue(): (T) -> Unit {
    val scope = rememberCoroutineScope()
    return { value ->
        scope.launch {
            LocalScPreferencesStore.current.setSetting(this@persistSettingValue, value)
        }
    }
}

@Composable
fun ScPref<Boolean>.Rendered() {
    val onCheckedChange = persistSettingValue()
    ScPrefLayout(
        clickAction = {
            InteractionAction.Invoke {
                onCheckedChange(!it)
                true
            }
        }
    ) { value, enabled ->
        Switch(
            checked = value,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
        )
    }
}

@Composable
fun <T> ScPref<T>.RenderedWithTextField() {
    ScPrefLayout { value, enabled ->
        var textFieldValue by remember { mutableStateOf(value.toString()) }
        var isError by remember { mutableStateOf(false) }
        val persistValue = persistSettingValue()
        OutlinedTextField(
            value = textFieldValue,
            onValueChange = {
                textFieldValue = it
                val parsed = parseType(it)
                if (parsed == null) {
                    isError = true
                } else {
                    isError = false
                    persistValue(parsed)
                }
            },
            isError = isError,
            enabled = enabled,
            modifier = Modifier.keyFocusable(
                role = FocusRole.TEXT_FIELD_SINGLE_LINE,
            ),
            singleLine = true,
            maxLines = 1,
        )
    }
}

@Composable
fun ScIntPref.Rendered() {
    val persist = persistSettingValue()
    ScPrefLayout(
        secondaryContent = { persistedValue, enabled ->
            Row(
                horizontalArrangement = Dimens.horizontalArrangementSmall,
                verticalAlignment = Alignment.CenterVertically
            ) {
                var value by remember(persistedValue) { mutableIntStateOf(persistedValue) }
                Text(
                    value.toString(),
                    modifier = Modifier.widthIn(min = 64.dp),
                )
                Slider(
                    value = value.toFloat(),
                    onValueChange = {
                        if (allowLiveSliderChange) {
                            persist(it.roundToInt())
                        } else {
                            value = it.roundToInt()
                        }
                    },
                    onValueChangeFinished = { persist(value) }.takeIf { !allowLiveSliderChange },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    valueRange = minValue.toFloat()..maxValue.toFloat(),
                    steps = (maxValue - minValue) / stepSize - 1,
                )
            }
        },
    )
}

@Composable
fun ScFloatPref.Rendered() {
    val persist = persistSettingValue()
    ScPrefLayout(
        secondaryContent = { persistedValue, enabled ->
            Row(
                horizontalArrangement = Dimens.horizontalArrangementSmall,
                verticalAlignment = Alignment.CenterVertically
            ) {
                var value by remember(persistedValue) { mutableFloatStateOf(persistedValue) }
                Text(
                    String.format(stringFormat, value),
                    modifier = Modifier.widthIn(min = 64.dp),
                )
                Slider(
                    value = value,
                    onValueChange = {
                        if (allowLiveSliderChange) {
                            persist(it)
                        } else {
                            value = it
                        }
                    },
                    onValueChangeFinished = { persist(value) }.takeIf { !allowLiveSliderChange },
                    modifier = Modifier.fillMaxWidth(),
                    enabled = enabled,
                    valueRange = minValue..maxValue,
                    steps = ((maxValue - minValue) / stepSize).roundToInt() - 1,
                )
            }
        },
    )
}

@Composable
fun <T> ScListPref<T>.Rendered() {
    val focusId = rememberFocusId()
    val currentValue = value()
    WithContextMenu(
        focusId = focusId,
        entries = remember(items, currentValue) {
            items.mapIndexed { index, item ->
                ContextMenuActionEntry(
                    title = item.name,
                    action = Action.Global.SetSetting,
                    actionArgs = persistentListOf(sKey, item.value.toString()),
                    decoration = if (currentValue == item.value) ContextMenuDecoration.CheckMark else null,
                    keyboardShortcut = index.keyboardShortcutFromIndex(),
                )
            }.toPersistentList()
        },
    ) { openContextMenu ->
        ScPrefLayout(
            focusId = focusId,
            valueToString = { value ->
                val item = items.find { it.value == value }
                if (item == null) {
                    Logger.withTag("ScListPref.Rendered").e("Failed to look up item name for value $value")
                    value.toString()
                } else {
                    item.name.render()
                }
            },
            selectionAsSummary = true,
            clickAction = { openContextMenu },
        )
    }
}


@Composable
fun ScViewOnlyPref.Rendered() {
    when (kind) {
        ScViewOnlyPref.Kind.PUSH_HISTORY -> {
            val dao = revengeDatabase.pushNotificationDao()
            val since by produceState(System.currentTimeMillis() - 24.hours.inWholeMilliseconds) {
                while (true) {
                    delay(1.minutes)
                    value = System.currentTimeMillis() - 24.hours.inWholeMilliseconds
                }
            }
            val stats = remember(dao, since) { dao.followTotalPushCountAndDuration(since) }
                .collectAsState(null).value
            ScPrefLayout(
                title = stringResource(titleRes),
                secondaryText = stringResource(
                    Res.string.pref_push_registrations_info_usage,
                    stats?.first ?: 0L,
                    (stats?.second ?: 0L).milliseconds.toString(),
                ),
                clickAction = {
                    InteractionAction.Navigate {
                        Destination.PushHistory()
                    }
                }
            )
        }
        ScViewOnlyPref.Kind.PUSH_REGISTRATIONS -> {
            val dao = revengeDatabase.pushNotificationDao()
            val registrations = remember(dao) { dao.followPushRegistrations() }
                .collectAsState(null).value
            val since by produceState(System.currentTimeMillis() - 24.hours.inWholeMilliseconds) {
                while (true) {
                    delay(1.minutes)
                    value = System.currentTimeMillis() - 24.hours.inWholeMilliseconds
                }
            }
            val stats = remember(dao, since) { dao.followPushStats(since) }
                .collectAsState(null).value
            if (registrations == null) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            } else if (registrations.isEmpty()) {
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    Text(stringResource(Res.string.pref_push_registrations_info_none))
                }
            } else {
                Column {
                    registrations.forEach { registration ->
                        val usage = stats?.find {
                            it.sessionId == registration.sessionId
                        }
                        val usageText = if (stats == null) "" else "\n" + stringResource(
                            Res.string.pref_push_registrations_info_usage,
                            usage?.pushCount ?: 0L,
                            (usage?.duration ?: 0L).milliseconds.toString(),
                        )
                        ScPrefLayout(
                            title = registration.sessionId,
                            secondaryText = stringResource(
                                Res.string.pref_push_registrations_info_summary,
                                registration.endpoint ?: "",
                                registration.gateway ?: "",
                                registration.homeserverRegistered.toString(),
                            ) + usageText,
                            clickAction = {
                                InteractionAction.Navigate {
                                    Destination.PushHistory(SessionId(registration.sessionId))
                                }
                            },
                        )
                    }
                }
            }
        }
    }
}
