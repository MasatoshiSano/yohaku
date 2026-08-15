package com.yohaku.ui.intention

import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.yohaku.AppGraph
import com.yohaku.R
import com.yohaku.data.db.GoalEntity
import com.yohaku.domain.GoalType
import com.yohaku.ui.theme.Spacing
import kotlinx.coroutines.launch

private const val MAX_CUSTOM_CHARS = 40

private enum class Step { Pick, Means }

/**
 * ありたい姿の選択 → (任意)手段を1つ提案。
 * 採点ではなく問い。「目標」という言葉は出さない。
 */
@Composable
fun IntentionScreen(
    initialText: String = "",
    allowSkip: Boolean = true,
    onBack: (() -> Unit)? = null,
    onDone: () -> Unit,
) {
    val scope = rememberCoroutineScope()
    val presets = INTENTION_OPTIONS.map { stringResource(it.textRes) }

    val restored = remember(initialText) { restoreSelection(initialText, presets) }
    var selected by remember(initialText) { mutableStateOf(restored.first) }
    var customText by remember(initialText) { mutableStateOf(restored.second) }
    var customSelected by remember(initialText) { mutableStateOf(restored.second.isNotBlank()) }
    var step by remember { mutableStateOf(Step.Pick) }
    var pendingMeans by remember { mutableStateOf<MeansOffer?>(null) }

    val chosen = composeIntention(
        presets = presets,
        selectedIndexes = selected,
        customText = if (customSelected) customText else "",
    )

    when (step) {
        Step.Pick -> IntentionPickStep(
            presets = presets,
            selected = selected,
            customText = customText,
            customSelected = customSelected,
            chosen = chosen,
            allowSkip = allowSkip,
            onBack = onBack,
            onTogglePreset = { index ->
                selected = if (index in selected) selected - index else selected + index
            },
            onToggleCustom = { customSelected = !customSelected },
            onCustomChange = {
                customText = it.take(MAX_CUSTOM_CHARS)
                customSelected = true
            },
            onSkip = {
                scope.launch {
                    AppGraph.settings.skipIntention()
                    onDone()
                }
            },
            onNext = {
                if (chosen.isBlank()) return@IntentionPickStep
                scope.launch {
                    AppGraph.settings.setIntention(chosen, AppGraph.todayEpochDay())
                    val offer = pickMeansOffer(selected)
                    if (offer == null) {
                        onDone()
                    } else {
                        pendingMeans = offer
                        step = Step.Means
                    }
                }
            },
        )
        Step.Means -> {
            val offer = pendingMeans
            if (offer != null) {
                MeansStep(
                    offer = offer,
                    onAccept = {
                        scope.launch {
                            acceptMeans(offer)
                            onDone()
                        }
                    },
                    onSkip = onDone,
                    onBack = { step = Step.Pick },
                )
            }
        }
    }
}

@Composable
private fun IntentionPickStep(
    presets: List<String>,
    selected: Set<Int>,
    customText: String,
    customSelected: Boolean,
    chosen: String,
    allowSkip: Boolean,
    onBack: (() -> Unit)?,
    onTogglePreset: (Int) -> Unit,
    onToggleCustom: () -> Unit,
    onCustomChange: (String) -> Unit,
    onSkip: () -> Unit,
    onNext: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .verticalScroll(rememberScrollState())
            .padding(horizontal = Spacing.screen),
    ) {
        Spacer(Modifier.height(Spacing.screen))
        if (onBack != null) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(R.string.action_back),
                    )
                }
                Spacer(Modifier.size(Spacing.card / 2))
            }
        }
        Text(
            text = stringResource(R.string.intention_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(Spacing.card))
        Text(
            text = stringResource(R.string.intention_lead),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.inner))

        Column(verticalArrangement = Arrangement.spacedBy(Spacing.card)) {
            presets.forEachIndexed { index, label ->
                IntentionCard(
                    text = label,
                    selected = index in selected,
                    onClick = { onTogglePreset(index) },
                )
            }
            CustomIntentionCard(
                selected = customSelected,
                text = customText,
                onSelect = onToggleCustom,
                onTextChange = onCustomChange,
            )
        }

        if (chosen.isNotBlank()) {
            Spacer(Modifier.height(Spacing.inner))
            Text(
                text = stringResource(R.string.intention_preview_label),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Spacer(Modifier.height(Spacing.card / 2))
            Text(
                text = chosen,
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }

        Spacer(Modifier.height(Spacing.inner))
        Button(
            onClick = onNext,
            enabled = chosen.isNotBlank(),
            modifier = Modifier.fillMaxWidth(),
        ) {
            Text(stringResource(R.string.intention_save))
        }
        if (allowSkip) {
            TextButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) {
                Text(stringResource(R.string.intention_skip))
            }
        }
        Spacer(Modifier.height(Spacing.screen))
    }
}

@Composable
private fun MeansStep(
    offer: MeansOffer,
    onAccept: () -> Unit,
    onSkip: () -> Unit,
    onBack: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = Spacing.screen),
    ) {
        Spacer(Modifier.height(Spacing.screen))
        IconButton(onClick = onBack) {
            Icon(
                Icons.AutoMirrored.Filled.ArrowBack,
                contentDescription = stringResource(R.string.action_back),
            )
        }
        Spacer(Modifier.height(Spacing.card))
        Text(
            text = stringResource(R.string.means_title),
            style = MaterialTheme.typography.headlineSmall,
        )
        Spacer(Modifier.height(Spacing.card))
        Text(
            text = stringResource(R.string.means_lead),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.inner))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(MaterialTheme.shapes.large)
                .background(MaterialTheme.colorScheme.surfaceContainer)
                .padding(Spacing.inner),
        ) {
            Text(
                text = stringResource(offer.promptRes, offer.limitMinutes),
                style = MaterialTheme.typography.titleMedium,
            )
            Spacer(Modifier.height(Spacing.card))
            Text(
                text = stringResource(offer.detailRes),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Spacer(Modifier.weight(1f))
        Button(onClick = onAccept, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.means_accept))
        }
        Spacer(Modifier.height(Spacing.card))
        OutlinedButton(onClick = onSkip, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(R.string.means_skip))
        }
        Spacer(Modifier.height(Spacing.screen))
    }
}

/** 複数の願いを「。」で一文に結ぶ。 */
internal fun composeIntention(
    presets: List<String>,
    selectedIndexes: Set<Int>,
    customText: String,
): String {
    val parts = buildList {
        selectedIndexes.sorted().forEach { idx ->
            presets.getOrNull(idx)?.let { add(it.trimEnd('。')) }
        }
        customText.trim().trimEnd('。').takeIf { it.isNotEmpty() }?.let { add(it) }
    }
    if (parts.isEmpty()) return ""
    if (parts.size == 1) return parts[0]
    return parts.joinToString("。") + "。"
}

internal fun restoreSelection(
    initialText: String,
    presets: List<String>,
): Pair<Set<Int>, String> {
    if (initialText.isBlank()) return emptySet<Int>() to ""
    val exact = presets.indexOf(initialText.trimEnd('。'))
    if (exact >= 0) return setOf(exact) to ""

    val parts = initialText.split('。').map { it.trim() }.filter { it.isNotEmpty() }
    val selected = linkedSetOf<Int>()
    val custom = mutableListOf<String>()
    parts.forEach { part ->
        val idx = presets.indexOf(part)
        if (idx >= 0) selected += idx else custom += part
    }
    if (selected.isEmpty() && custom.isEmpty() && initialText.isNotBlank()) {
        return emptySet<Int>() to initialText.trim()
    }
    return selected to custom.joinToString("。")
}

private suspend fun acceptMeans(offer: MeansOffer) {
    // 既存の合計上限があれば上書きせず、未作成のときだけそっと足す
    val existing = AppGraph.goals.enabledGoals().any { it.type == GoalType.TOTAL }
    if (existing) return
    AppGraph.goals.upsert(
        GoalEntity(
            type = GoalType.TOTAL,
            packageName = null,
            limitMinutes = offer.limitMinutes,
            enabled = true,
            createdAt = 0L,
        ),
    )
}

@Composable
private fun IntentionCard(text: String, selected: Boolean, onClick: () -> Unit) {
    val border = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val bg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(bg)
            .border(1.dp, border, MaterialTheme.shapes.large)
            .clickable(onClick = onClick)
            .padding(Spacing.inner),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimaryContainer
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

@Composable
private fun CustomIntentionCard(
    selected: Boolean,
    text: String,
    onSelect: () -> Unit,
    onTextChange: (String) -> Unit,
) {
    val border = if (selected) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.outlineVariant
    }
    val bg = if (selected) {
        MaterialTheme.colorScheme.primaryContainer
    } else {
        MaterialTheme.colorScheme.surfaceContainer
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(MaterialTheme.shapes.large)
            .background(bg)
            .border(1.dp, border, MaterialTheme.shapes.large)
            .clickable(onClick = onSelect)
            .padding(Spacing.inner),
    ) {
        Text(
            text = stringResource(R.string.intention_custom_hint),
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Spacer(Modifier.height(Spacing.card / 2))
        BasicTextField(
            value = text,
            onValueChange = onTextChange,
            textStyle = MaterialTheme.typography.titleMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MaterialTheme.colorScheme.primary),
            modifier = Modifier.fillMaxWidth(),
            decorationBox = { inner ->
                if (text.isEmpty()) {
                    Text(
                        text = stringResource(R.string.intention_custom_placeholder),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                inner()
            },
        )
    }
}
