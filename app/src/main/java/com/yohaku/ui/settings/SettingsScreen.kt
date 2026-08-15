package com.yohaku.ui.settings

import android.app.TimePickerDialog
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.yohaku.AppGraph
import com.yohaku.BuildConfig
import com.yohaku.R
import com.yohaku.data.AppSettings
import com.yohaku.data.PurchaseResult
import com.yohaku.data.ThemeMode
import com.yohaku.ui.theme.Spacing
import kotlinx.coroutines.launch

@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onOpenPaywall: () -> Unit,
    onEditIntention: () -> Unit,
) {
    // 設定の読み書きはAppGraph直で足りる(専用VMは持たない)
    val settings by AppGraph.settings.settings.collectAsState(initial = AppSettings())
    val isPro by AppGraph.billing.isPro.collectAsState(initial = false)
    val scope = rememberCoroutineScope()
    val context = LocalContext.current
    var restoring by remember { mutableStateOf(false) }
    var restoreMessage by remember { mutableStateOf<String?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen),
    ) {
        Spacer(Modifier.height(Spacing.screen))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Spacer(Modifier.size(Spacing.card / 2))
            Text(stringResource(R.string.settings_title), style = MaterialTheme.typography.headlineSmall)
        }

        // ありたい姿
        Section(stringResource(R.string.settings_intention))
        Text(
            text = settings.intentionText.ifBlank { stringResource(R.string.settings_intention_empty) },
            style = MaterialTheme.typography.bodyLarge,
            color = if (settings.intentionText.isBlank()) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
        Spacer(Modifier.height(Spacing.card / 2))
        OutlinedButton(onClick = onEditIntention, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.settings_intention_edit))
        }

        // 見た目
        Section(stringResource(R.string.settings_appearance))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.card / 2)) {
            ThemeChip(stringResource(R.string.settings_theme_system), settings.themeMode == ThemeMode.SYSTEM) {
                scope.launch { AppGraph.settings.setThemeMode(ThemeMode.SYSTEM) }
            }
            ThemeChip(stringResource(R.string.settings_theme_light), settings.themeMode == ThemeMode.LIGHT) {
                scope.launch { AppGraph.settings.setThemeMode(ThemeMode.LIGHT) }
            }
            ThemeChip(stringResource(R.string.settings_theme_dark), settings.themeMode == ThemeMode.DARK) {
                scope.launch { AppGraph.settings.setThemeMode(ThemeMode.DARK) }
            }
        }
        Spacer(Modifier.height(Spacing.card))
        ToggleRow(
            title = stringResource(R.string.settings_dynamic_color),
            checked = settings.dynamicColor,
        ) { scope.launch { AppGraph.settings.setDynamicColor(it) } }

        // おしらせ
        Section(stringResource(R.string.settings_notify))
        Text(
            text = stringResource(R.string.settings_quiet_desc),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.card / 2))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.card)) {
            TimeField(
                label = stringResource(R.string.settings_quiet_start),
                minutes = settings.quietStartMinutes,
            ) { h, m ->
                scope.launch { AppGraph.settings.setQuietHours(h * 60 + m, settings.quietEndMinutes) }
            }
            TimeField(
                label = stringResource(R.string.settings_quiet_end),
                minutes = settings.quietEndMinutes,
            ) { h, m ->
                scope.launch { AppGraph.settings.setQuietHours(settings.quietStartMinutes, h * 60 + m) }
            }
        }
        Spacer(Modifier.height(Spacing.card))
        ToggleRow(
            title = stringResource(R.string.settings_weekly_summary),
            checked = settings.weeklySummaryEnabled,
        ) { scope.launch { AppGraph.settings.setWeeklySummaryEnabled(it) } }

        // Pro
        Section(stringResource(R.string.settings_pro))
        if (isPro) {
            Text(stringResource(R.string.settings_pro_active), style = MaterialTheme.typography.bodyLarge)
        } else {
            OutlinedButton(onClick = onOpenPaywall, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.settings_get_pro))
            }
            Spacer(Modifier.height(Spacing.card / 2))
        }
        OutlinedButton(
            onClick = {
                scope.launch {
                    restoring = true
                    restoreMessage = null
                    restoreMessage = when (AppGraph.billing.restore()) {
                        is PurchaseResult.Success -> context.getString(R.string.paywall_msg_restored)
                        is PurchaseResult.NothingToRestore ->
                            context.getString(R.string.paywall_msg_nothing_to_restore)
                        is PurchaseResult.Offline -> context.getString(R.string.paywall_msg_offline)
                        else -> context.getString(R.string.paywall_msg_error)
                    }
                    restoring = false
                }
            },
            enabled = !restoring,
            modifier = Modifier.fillMaxWidth(),
        ) { Text(stringResource(R.string.settings_restore)) }
        restoreMessage?.let {
            Spacer(Modifier.height(Spacing.card / 2))
            Text(
                text = it,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        // このアプリ
        Section(stringResource(R.string.settings_about))
        Text(
            text = stringResource(R.string.settings_version, BuildConfig.VERSION_NAME),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.screen))
    }
}

@Composable
private fun Section(title: String) {
    Spacer(Modifier.height(Spacing.inner))
    Text(
        text = title,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.primary,
    )
    Spacer(Modifier.height(Spacing.card / 2))
}

@Composable
private fun ThemeChip(label: String, selected: Boolean, onClick: () -> Unit) {
    FilterChip(selected = selected, onClick = onClick, label = { Text(label) })
}

@Composable
private fun ToggleRow(title: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, style = MaterialTheme.typography.bodyLarge, modifier = Modifier.weight(1f))
        Switch(checked = checked, onCheckedChange = onChange)
    }
}

@Composable
private fun TimeField(label: String, minutes: Int, onPicked: (hour: Int, minute: Int) -> Unit) {
    val context = LocalContext.current
    val h = minutes / 60
    val m = minutes % 60
    Column {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(4.dp))
        OutlinedButton(onClick = {
            TimePickerDialog(context, { _, hh, mm -> onPicked(hh, mm) }, h, m, true).show()
        }) {
            Text("%02d:%02d".format(h, m))
        }
    }
}
