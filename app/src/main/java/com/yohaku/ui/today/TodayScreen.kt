package com.yohaku.ui.today

import androidx.compose.foundation.background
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yohaku.R
import com.yohaku.data.ReflectionMark
import com.yohaku.domain.GoalProgress
import com.yohaku.domain.GoalType
import com.yohaku.ui.components.GoalRing
import com.yohaku.ui.formatComparison
import com.yohaku.ui.formatDuration
import com.yohaku.ui.theme.Spacing
import com.yohaku.ui.theme.appColor

@Composable
fun TodayScreen(
    onOpenGoals: () -> Unit,
    onOpenHistory: () -> Unit,
    onOpenSettings: () -> Unit,
) {
    val vm = viewModel<TodayViewModel>()
    val state by vm.uiState.collectAsState()
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()

    // 表示されている間だけ更新する。画面を離れれば止まり、戻れば即座に測り直す
    LaunchedEffect(Unit) { vm.tickWhileVisible() }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = Spacing.screen),
    ) {
        Spacer(Modifier.height(Spacing.screen))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = stringResource(R.string.today_title),
                style = MaterialTheme.typography.headlineSmall,
                modifier = Modifier.weight(1f),
            )
            IconButton(onClick = onOpenGoals) {
                Icon(Icons.Filled.Star, contentDescription = stringResource(R.string.action_goals))
            }
            IconButton(onClick = onOpenHistory) {
                Icon(Icons.Filled.DateRange, contentDescription = stringResource(R.string.action_history))
            }
            IconButton(onClick = onOpenSettings) {
                Icon(Icons.Filled.Settings, contentDescription = stringResource(R.string.action_settings))
            }
        }

        if (!state.permissionGranted) {
            PermissionBanner()
            return@Column
        }

        if (state.intentionText.isNotBlank()) {
            Spacer(Modifier.height(Spacing.card))
            Text(
                text = state.intentionText,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (state.showCheckIn) {
            Spacer(Modifier.height(Spacing.card))
            NightCheckIn(
                totalMinutes = state.totalMinutes,
                onGood = { vm.reflect(ReflectionMark.GOOD) },
                onMixed = { vm.reflect(ReflectionMark.MIXED) },
            )
        } else if (state.todayReflection != ReflectionMark.NONE) {
            Spacer(Modifier.height(Spacing.card / 2))
            Text(
                text = stringResource(
                    if (state.todayReflection == ReflectionMark.GOOD) {
                        R.string.today_checkin_done_good
                    } else {
                        R.string.today_checkin_done_mixed
                    },
                ),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        Spacer(Modifier.height(Spacing.inner))
        // 合計時間(主役)
        Text(
            text = formatDuration(context, state.totalMinutes),
            style = MaterialTheme.typography.displayLarge,
            fontWeight = FontWeight.SemiBold,
        )
        state.diffYesterday?.let {
            Text(
                text = formatComparison(context, stringResource(R.string.label_yesterday), it),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        if (state.goals.isNotEmpty()) {
            Spacer(Modifier.height(Spacing.card))
            GoalsStrip(
                goals = state.goals,
                labels = state.rows.associate { it.packageName to it.label },
                dark = dark,
                onClick = onOpenGoals,
            )
        }

        Spacer(Modifier.height(Spacing.card))
        LazyColumn(verticalArrangement = Arrangement.spacedBy(Spacing.card / 2)) {
            items(state.rows, key = { it.packageName }) { row ->
                AppUsageRow(row.label, row.minutes, appColor(row.colorIndex, dark), state.totalMinutes)
            }
        }
    }
}

/** きょう画面の目標ダイジェスト(リング横並び)。タップで目標画面へ。 */
@Composable
private fun GoalsStrip(
    goals: List<GoalProgress>,
    labels: Map<String, String>,
    dark: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .clickable(onClick = onClick)
            .padding(Spacing.inner),
        horizontalArrangement = Arrangement.spacedBy(Spacing.inner),
    ) {
        goals.take(4).forEach { gp ->
            val caption = if (gp.goal.type == GoalType.TOTAL) {
                stringResource(R.string.goals_total_label)
            } else {
                gp.goal.packageName?.let { labels[it] ?: it } ?: ""
            }
            val color = if (gp.goal.type == GoalType.TOTAL) {
                MaterialTheme.colorScheme.primary
            } else {
                appColor((gp.goal.packageName?.hashCode() ?: 0).let { if (it < 0) -it else it } % 8, dark)
            }
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                GoalRing(ratio = gp.ratio, color = color, diameter = 48.dp, stroke = 5.dp) {
                    Text("${(gp.ratio * 100).toInt()}%", style = MaterialTheme.typography.labelMedium)
                }
                Spacer(Modifier.height(4.dp))
                Text(
                    text = caption,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AppUsageRow(label: String, minutes: Int, color: Color, total: Int) {
    val context = LocalContext.current
    val fraction = if (total > 0) minutes.toFloat() / total else 0f
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(Spacing.inner),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(modifier = Modifier.size(12.dp).clip(CircleShape).background(color))
        Spacer(Modifier.size(Spacing.card))
        Column(modifier = Modifier.weight(1f)) {
            Text(label, style = MaterialTheme.typography.bodyLarge, maxLines = 1)
            Spacer(Modifier.height(4.dp))
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction.coerceIn(0.02f, 1f))
                    .height(4.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color),
            )
        }
        Spacer(Modifier.size(Spacing.card))
        Text(formatDuration(context, minutes), style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun PermissionBanner() {
    Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(
            text = stringResource(R.string.today_permission_lost),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

/** 夜だけ出す軽い自己申告。判定せず、記録は横に材料として添える。 */
@Composable
private fun NightCheckIn(
    totalMinutes: Int,
    onGood: () -> Unit,
    onMixed: () -> Unit,
) {
    val context = LocalContext.current
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(Spacing.inner),
    ) {
        Text(
            text = stringResource(R.string.today_checkin_prompt),
            style = MaterialTheme.typography.titleMedium,
        )
        Spacer(Modifier.height(Spacing.card / 2))
        Text(
            text = stringResource(
                R.string.today_checkin_aside,
                formatDuration(context, totalMinutes),
            ),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.card))
        Row(horizontalArrangement = Arrangement.spacedBy(Spacing.card)) {
            OutlinedButton(onClick = onGood, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.today_checkin_good))
            }
            OutlinedButton(onClick = onMixed, modifier = Modifier.weight(1f)) {
                Text(stringResource(R.string.today_checkin_mixed))
            }
        }
    }
}
