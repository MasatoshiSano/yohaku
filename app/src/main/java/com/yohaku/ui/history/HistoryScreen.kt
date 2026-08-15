package com.yohaku.ui.history

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yohaku.R
import com.yohaku.domain.Trend
import com.yohaku.ui.formatDuration
import com.yohaku.ui.theme.Spacing
import java.time.LocalDate
import java.time.format.TextStyle
import java.util.Locale

@Composable
fun HistoryScreen(onBack: () -> Unit, onOpenStory: () -> Unit) {
    val vm = viewModel<HistoryViewModel>()
    val state by vm.ui.collectAsState()
    val context = LocalContext.current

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
            Text(stringResource(R.string.history_title), style = MaterialTheme.typography.headlineSmall)
        }

        Spacer(Modifier.height(Spacing.inner))

        // 週ナビゲーション
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = vm::prevWeek, enabled = state.canGoPrev) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowLeft, contentDescription = stringResource(R.string.history_prev))
            }
            Text(
                text = if (state.isThisWeek) stringResource(R.string.history_this_week)
                else weekRangeLabel(state.weekStartDay),
                style = MaterialTheme.typography.titleMedium,
            )
            IconButton(onClick = vm::nextWeek, enabled = state.canGoNext) {
                Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = stringResource(R.string.history_next))
            }
        }

        Spacer(Modifier.height(Spacing.inner))

        // 前週比サマリー(主役)
        state.summary?.let { c ->
            val dur = formatDuration(context, c.diffMinutes)
            val text = when (c.trend) {
                Trend.LESS -> stringResource(R.string.history_summary_less, dur)
                Trend.MORE -> stringResource(R.string.history_summary_more, dur)
                Trend.SAME -> stringResource(R.string.history_summary_same)
            }
            Text(text, style = MaterialTheme.typography.displayMedium, fontWeight = FontWeight.SemiBold)
            Spacer(Modifier.height(Spacing.inner))
        }

        Text(
            text = stringResource(R.string.history_total, formatDuration(context, state.weekTotalMinutes)),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        Spacer(Modifier.height(Spacing.card))
        WeekChart(state.bars)

        Spacer(Modifier.height(Spacing.card / 2))
        Text(
            text = stringResource(R.string.history_missing_note),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )

        // 数字の下に、意味のほうへの入口を置く
        Spacer(Modifier.weight(1f))
        OutlinedButton(onClick = onOpenStory, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.story_open))
        }
        Spacer(Modifier.height(Spacing.card))
    }
}

@Composable
private fun WeekChart(bars: List<DayBar>) {
    val context = LocalContext.current
    val maxMinutes = (bars.maxOfOrNull { it.minutes } ?: 0).coerceAtLeast(1)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(160.dp),
        horizontalArrangement = Arrangement.spacedBy(Spacing.card / 2),
        verticalAlignment = Alignment.Bottom,
    ) {
        bars.forEach { bar ->
            Column(
                modifier = Modifier.weight(1f).fillMaxHeight(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Bottom,
            ) {
                // 値ラベル(記録ある日のみ)
                if (!bar.missing && !bar.isFuture && bar.minutes > 0) {
                    Text(
                        text = formatDuration(context, bar.minutes),
                        style = MaterialTheme.typography.labelMedium,
                        maxLines = 1,
                    )
                    Spacer(Modifier.height(4.dp))
                }
                Box(
                    modifier = Modifier.weight(1f).fillMaxWidth().padding(horizontal = 2.dp),
                    contentAlignment = Alignment.BottomCenter,
                ) {
                    val fraction = (bar.minutes.toFloat() / maxMinutes).coerceIn(0f, 1f)
                    val color = when {
                        bar.missing || bar.isFuture -> MaterialTheme.colorScheme.outlineVariant
                        bar.isToday -> MaterialTheme.colorScheme.primary
                        else -> MaterialTheme.colorScheme.secondary
                    }
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .fillMaxHeight(if (bar.missing || bar.isFuture) 0.02f else fraction.coerceAtLeast(0.02f))
                            .clip(RoundedCornerShape(topStart = 6.dp, topEnd = 6.dp))
                            .background(color),
                    )
                }
                Spacer(Modifier.height(6.dp))
                Text(
                    text = weekdayNarrow(bar.epochDay),
                    style = MaterialTheme.typography.labelMedium,
                    color = if (bar.isToday) MaterialTheme.colorScheme.primary
                    else MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
}

private fun weekdayNarrow(epochDay: Long): String =
    LocalDate.ofEpochDay(epochDay).dayOfWeek.getDisplayName(TextStyle.NARROW, Locale.getDefault())

private fun weekRangeLabel(weekStartDay: Long): String {
    val start = LocalDate.ofEpochDay(weekStartDay)
    val end = start.plusDays(6)
    return "${start.monthValue}/${start.dayOfMonth}–${end.monthValue}/${end.dayOfMonth}"
}
