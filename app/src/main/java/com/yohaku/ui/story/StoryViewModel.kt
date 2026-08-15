package com.yohaku.ui.story

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yohaku.AppGraph
import com.yohaku.data.BillingRepository
import com.yohaku.data.ReflectionRepository
import com.yohaku.data.SettingsRepository
import com.yohaku.data.UsageRepository
import com.yohaku.domain.STORY_WINDOW_DAYS
import com.yohaku.domain.Story
import com.yohaku.domain.buildStory
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class StoryUiState(
    val loading: Boolean = true,
    val isPro: Boolean = false,
    val story: Story? = null,
)

/**
 * 物語ふりかえりのViewModel。
 *
 * 生データを隠すのではなく(ADR-0001)、ありたい姿・自己申告・実データを
 * 合成して初めて生まれる「意味」を組み立てる。合成そのものは純粋関数(domain/Story)。
 */
class StoryViewModel @JvmOverloads constructor(
    private val usage: UsageRepository = AppGraph.usage,
    private val settings: SettingsRepository = AppGraph.settings,
    private val reflections: ReflectionRepository = AppGraph.reflections,
    private val billing: BillingRepository = AppGraph.billing,
    private val today: () -> Long = AppGraph::todayEpochDay,
) : ViewModel() {

    private val _ui = MutableStateFlow(StoryUiState())
    val ui: StateFlow<StoryUiState> = _ui.asStateFlow()

    init {
        viewModelScope.launch {
            val todayDay = today()
            // 直近4週とその前の4週=56日分
            val from = todayDay - (STORY_WINDOW_DAYS * 2 - 1)
            val app = settings.current()
            val totals = usage.observeRangeTotals(from, todayDay).first()
            val marks = reflections.range(from, todayDay)
            _ui.update {
                it.copy(
                    loading = false,
                    story = buildStory(
                        intentionText = app.intentionText,
                        intentionSetEpochDay = app.intentionSetAtEpochDay,
                        today = todayDay,
                        reflections = marks,
                        dailyMinutes = totals,
                    ),
                )
            }
        }
        viewModelScope.launch {
            billing.isPro.collect { pro -> _ui.update { it.copy(isPro = pro) } }
        }
    }
}
