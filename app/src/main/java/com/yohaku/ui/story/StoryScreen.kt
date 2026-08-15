package com.yohaku.ui.story

import androidx.compose.foundation.background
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
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.lifecycle.viewmodel.compose.viewModel
import com.yohaku.R
import com.yohaku.domain.Story
import com.yohaku.domain.Trend
import com.yohaku.ui.formatDuration
import com.yohaku.ui.theme.Spacing

/**
 * 物語ふりかえり(Pro)。
 *
 * 隠しているのは「生の記録」ではなく、記録から編まれた意味のほう。
 * 日々の数字そのものは、ふりかえり画面で誰でも全期間見られる(ADR-0001)。
 */
@Composable
fun StoryScreen(onBack: () -> Unit, onOpenPaywall: () -> Unit) {
    val vm = viewModel<StoryViewModel>()
    val state by vm.ui.collectAsState()
    StoryContent(state = state, onBack = onBack, onOpenPaywall = onOpenPaywall)
}

/**
 * 状態を受け取るだけの描画。ViewModelにもAppGraphにも触れないため、
 * どの状態でも UIテストから直接組み立てて確認できる。
 */
@Composable
fun StoryContent(
    state: StoryUiState,
    onBack: () -> Unit,
    onOpenPaywall: () -> Unit,
) {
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
                Icon(
                    Icons.AutoMirrored.Filled.ArrowBack,
                    contentDescription = stringResource(R.string.action_back),
                )
            }
            Spacer(Modifier.size(Spacing.card / 2))
            Text(stringResource(R.string.story_title), style = MaterialTheme.typography.headlineSmall)
        }

        Spacer(Modifier.height(Spacing.inner))

        when {
            state.loading -> Unit
            !state.isPro -> Locked(onOpenPaywall)
            else -> when (val s = state.story) {
                null -> Unit
                is Story.NoIntention -> Quiet(stringResource(R.string.story_no_intention))
                is Story.Gathering -> Quiet(
                    if (s.daysRemaining > 0) {
                        stringResource(R.string.story_gathering, s.daysRemaining)
                    } else {
                        stringResource(R.string.story_gathering_no_data)
                    },
                )
                is Story.Ready -> Ready(s)
            }
        }
        Spacer(Modifier.height(Spacing.screen))
    }
}

@Composable
private fun Ready(s: Story.Ready) {
    val context = LocalContext.current

    Text(
        text = stringResource(R.string.story_intention_quote, s.intentionText),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(Spacing.card))
    Text(
        text = stringResource(R.string.story_weeks, s.weeks),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )

    Spacer(Modifier.height(Spacing.screen))

    // 本人の申告が主役。アプリは採点しない
    Text(
        text = stringResource(R.string.story_marks, s.goodDays, s.mixedDays),
        style = MaterialTheme.typography.displaySmall,
        fontWeight = FontWeight.SemiBold,
    )

    Spacer(Modifier.height(Spacing.screen))

    Text(
        text = stringResource(R.string.story_average, formatDuration(context, s.recentAverageMinutes)),
        style = MaterialTheme.typography.bodyLarge,
    )
    Spacer(Modifier.height(Spacing.card))

    val change = s.change
    Text(
        text = if (change == null) {
            stringResource(R.string.story_change_none)
        } else {
            val dur = formatDuration(context, change.diffMinutes)
            when (change.trend) {
                Trend.LESS -> stringResource(R.string.story_change_less, dur)
                Trend.MORE -> stringResource(R.string.story_change_more, dur)
                Trend.SAME -> stringResource(R.string.story_change_same)
            }
        },
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Quiet(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun Locked(onOpenPaywall: () -> Unit) {
    Text(
        text = stringResource(R.string.story_locked_title),
        style = MaterialTheme.typography.titleLarge,
        fontWeight = FontWeight.SemiBold,
    )
    Spacer(Modifier.height(Spacing.card))
    Text(
        text = stringResource(R.string.story_locked_body),
        style = MaterialTheme.typography.bodyLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
    Spacer(Modifier.height(Spacing.screen))
    Button(onClick = onOpenPaywall, modifier = Modifier.fillMaxWidth()) {
        Text(stringResource(R.string.story_locked_cta))
    }
}
