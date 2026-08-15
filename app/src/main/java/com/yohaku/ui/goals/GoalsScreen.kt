package com.yohaku.ui.goals

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yohaku.R
import com.yohaku.domain.GoalType
import com.yohaku.ui.components.GoalRing
import com.yohaku.ui.formatDuration
import com.yohaku.ui.theme.Spacing
import com.yohaku.ui.theme.appColor

/** 上限のプリセット(分)。 */
private val LIMIT_PRESETS = listOf(30, 60, 90, 120, 180, 240)

/** 編集中の目標(nullは新規)。 */
private data class Editing(
    val id: Long,
    val type: Int,
    val packageName: String?,
    val limitMinutes: Int,
    val createdAt: Long,
)

@Composable
fun GoalsScreen(onBack: () -> Unit) {
    val vm = viewModel<GoalsViewModel>()
    val state by vm.ui.collectAsState()
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()

    var editing by remember { mutableStateOf<Editing?>(null) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = Spacing.screen),
    ) {
        Spacer(Modifier.height(Spacing.screen))
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(R.string.action_back))
            }
            Spacer(Modifier.size(Spacing.card / 2))
            Text(stringResource(R.string.goals_title), style = MaterialTheme.typography.headlineSmall)
        }
        Text(
            text = stringResource(R.string.goals_subtitle),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = Spacing.inner + Spacing.touchTarget),
        )

        Spacer(Modifier.height(Spacing.inner))

        if (state.rows.isEmpty()) {
            Box(modifier = Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) {
                Text(
                    text = stringResource(R.string.goals_empty),
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f),
                verticalArrangement = Arrangement.spacedBy(Spacing.card),
            ) {
                items(state.rows, key = { it.entity.id }) { row ->
                    val color = if (row.entity.type == GoalType.TOTAL) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        appColor(row.colorIndex, dark)
                    }
                    GoalCard(
                        title = row.appLabel ?: stringResource(R.string.goals_total_label),
                        usedMinutes = row.progress.usedMinutes,
                        limitMinutes = row.entity.limitMinutes,
                        ratio = row.progress.ratio,
                        color = color,
                        onClick = {
                            editing = Editing(
                                row.entity.id, row.entity.type, row.entity.packageName,
                                row.entity.limitMinutes, row.entity.createdAt,
                            )
                        },
                        onDelete = { vm.delete(row.entity.id) },
                    )
                }
            }
        }

        Button(
            onClick = { editing = Editing(0L, GoalType.TOTAL, null, 60, 0L) },
            modifier = Modifier.fillMaxWidth().padding(vertical = Spacing.card),
        ) {
            Icon(Icons.Filled.Add, contentDescription = null)
            Spacer(Modifier.size(Spacing.card / 2))
            Text(stringResource(R.string.goals_add))
        }
    }

    editing?.let { e ->
        GoalEditDialog(
            initial = e,
            apps = state.apps,
            onDismiss = { editing = null },
            onSave = { type, pkg, limit ->
                vm.save(e.id, type, pkg, limit, e.createdAt)
                editing = null
            },
        )
    }
}

@Composable
private fun GoalCard(
    title: String,
    usedMinutes: Int,
    limitMinutes: Int,
    ratio: Float,
    color: Color,
    onClick: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val over = usedMinutes > limitMinutes
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .background(MaterialTheme.colorScheme.surfaceContainer, MaterialTheme.shapes.large)
            .padding(Spacing.inner),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        GoalRing(ratio = ratio, color = color, diameter = 56.dp) {
            val pct = (ratio * 100).toInt()
            Text("$pct%", style = MaterialTheme.typography.labelMedium)
        }
        Spacer(Modifier.size(Spacing.inner))
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatDuration(context, usedMinutes),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                )
                Spacer(Modifier.size(4.dp))
                Text(
                    text = stringResource(R.string.goals_of, formatDuration(context, limitMinutes)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            val remainingMin = limitMinutes - usedMinutes
            Text(
                text = if (over) {
                    stringResource(R.string.goals_over, formatDuration(context, -remainingMin))
                } else {
                    stringResource(R.string.goals_remaining, formatDuration(context, remainingMin))
                },
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        IconButton(onClick = onDelete) {
            Icon(
                Icons.Filled.Delete,
                contentDescription = stringResource(R.string.goals_delete),
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
private fun GoalEditDialog(
    initial: Editing,
    apps: List<AppChoice>,
    onDismiss: () -> Unit,
    onSave: (type: Int, packageName: String?, limitMinutes: Int) -> Unit,
) {
    val context = LocalContext.current
    var type by remember { mutableStateOf(initial.type) }
    var pkg by remember { mutableStateOf(initial.packageName) }
    var limit by remember { mutableStateOf(initial.limitMinutes) }
    var appMenuOpen by remember { mutableStateOf(false) }

    val valid = limit > 0 && (type == GoalType.TOTAL || pkg != null)

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(R.string.goals_edit_title)) },
        text = {
            Column {
                Text(stringResource(R.string.goals_type), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(Spacing.card / 2))
                Row(horizontalArrangement = Arrangement.spacedBy(Spacing.card / 2)) {
                    FilterChip(
                        selected = type == GoalType.TOTAL,
                        onClick = { type = GoalType.TOTAL; pkg = null },
                        label = { Text(stringResource(R.string.goals_type_total)) },
                    )
                    FilterChip(
                        selected = type == GoalType.PER_APP,
                        onClick = { type = GoalType.PER_APP },
                        label = { Text(stringResource(R.string.goals_type_per_app)) },
                    )
                }

                if (type == GoalType.PER_APP) {
                    Spacer(Modifier.height(Spacing.inner))
                    Text(stringResource(R.string.goals_app), style = MaterialTheme.typography.labelMedium)
                    Spacer(Modifier.height(Spacing.card / 2))
                    Box {
                        OutlinedButton(onClick = { appMenuOpen = true }, modifier = Modifier.fillMaxWidth()) {
                            Text(
                                text = apps.firstOrNull { it.packageName == pkg }?.label
                                    ?: pkg ?: stringResource(R.string.goals_app_select),
                                maxLines = 1,
                            )
                        }
                        DropdownMenu(expanded = appMenuOpen, onDismissRequest = { appMenuOpen = false }) {
                            apps.forEach { app ->
                                DropdownMenuItem(
                                    text = { Text(app.label, maxLines = 1) },
                                    onClick = { pkg = app.packageName; appMenuOpen = false },
                                )
                            }
                        }
                    }
                }

                Spacer(Modifier.height(Spacing.inner))
                Text(stringResource(R.string.goals_limit), style = MaterialTheme.typography.labelMedium)
                Spacer(Modifier.height(Spacing.card / 2))
                Column(verticalArrangement = Arrangement.spacedBy(Spacing.card / 2)) {
                    LIMIT_PRESETS.chunked(3).forEach { rowItems ->
                        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.card / 2)) {
                            rowItems.forEach { m ->
                                FilterChip(
                                    selected = limit == m,
                                    onClick = { limit = m },
                                    label = { Text(formatDuration(context, m)) },
                                )
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(type, pkg.takeIf { type == GoalType.PER_APP }, limit) }, enabled = valid) {
                Text(stringResource(R.string.goals_save))
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(R.string.goals_cancel)) }
        },
    )
}
