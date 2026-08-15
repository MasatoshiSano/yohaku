package com.yohaku.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yohaku.AppGraph
import com.yohaku.data.GoalRepository
import com.yohaku.data.ReflectionMark
import com.yohaku.data.ReflectionRepository
import com.yohaku.data.SettingsRepository
import com.yohaku.data.UsageRepository
import com.yohaku.domain.Comparison
import com.yohaku.domain.GoalProgress
import com.yohaku.domain.compare
import com.yohaku.domain.goalProgress
import com.yohaku.domain.isQuietTime
import com.yohaku.domain.toMinutesOfDay
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import java.time.LocalTime

/** きょう画面の1アプリ行。 */
data class TodayAppRow(val packageName: String, val label: String, val minutes: Int, val colorIndex: Int)

data class TodayUiState(
    val loading: Boolean = true,
    val permissionGranted: Boolean = true,
    val totalMinutes: Int = 0,
    val rows: List<TodayAppRow> = emptyList(),
    val diffYesterday: Comparison? = null,
    val diffLastWeekSameDay: Comparison? = null,
    val goals: List<GoalProgress> = emptyList(),
    val intentionText: String = "",
    /** 静かな時間帯中で、まだきょうの自己申告が無いとき true。 */
    val showCheckIn: Boolean = false,
    val todayReflection: ReflectionMark = ReflectionMark.NONE,
)

/**
 * きょう画面のViewModel。フォアグラウンドの即時メモリ集計(liveTodayMinutes)+
 * epochDay内の単調表示ガード(critic M-8/N-2)。
 */
class TodayViewModel @JvmOverloads constructor(
    private val usage: UsageRepository = AppGraph.usage,
    private val goalRepo: GoalRepository = AppGraph.goals,
    private val settings: SettingsRepository = AppGraph.settings,
    private val reflections: ReflectionRepository = AppGraph.reflections,
    private val today: () -> Long = AppGraph::todayEpochDay,
    private val nowMinutes: () -> Int = { LocalTime.now().toMinutesOfDay() },
) : ViewModel() {

    private val _uiState = MutableStateFlow(TodayUiState())
    val uiState: StateFlow<TodayUiState> = _uiState.asStateFlow()

    // 単調ガードの対象日と、パッケージ別の表示最大値(日境界でリセット)
    private var guardDay = -1L
    private val guardMax = HashMap<String, Int>()

    /**
     * 定期更新。画面が表示されている間だけ回す(呼び出し側の LaunchedEffect が所有する)。
     *
     * 以前は init で無限ループを回していたため、ふりかえりや設定を開いている間も
     * 30秒ごとにUsageStatsを舐め続け、画面に戻っても最大30秒古い値が見えていた。
     */
    suspend fun tickWhileVisible() {
        while (true) {
            refresh()
            delay(TICK_MS)
        }
    }

    fun refresh() {
        viewModelScope.launch {
            if (!usage.hasPermission()) {
                _uiState.update { it.copy(loading = false, permissionGranted = false) }
                return@launch
            }
            val day = today()
            if (day != guardDay) {  // 日境界で単調ガードをリセット(N-2)
                guardDay = day
                guardMax.clear()
            }

            // 当日はライブ集計(メモリ)。過去日比較はDBの確定値
            val live = usage.liveTodayMinutes(day)
            val guarded = live.mapValues { (pkg, m) ->
                val prev = guardMax[pkg] ?: 0
                val v = maxOf(prev, m)
                guardMax[pkg] = v
                v
            }

            val rows = guarded.entries
                .sortedByDescending { it.value }
                .mapIndexed { idx, e -> TodayAppRow(e.key, usage.label(e.key), e.value, idx) }
            val total = guarded.values.sum()

            val yesterday = usage.dayUsageMinutes(day - 1).values.sum()
            val lastWeek = usage.dayUsageMinutes(day - 7).values.sum()

            val goals = goalProgress(goalRepo.enabledGoals(), guarded)
            val app = settings.current()
            val todayMark = reflections.markFor(day)
            val night = isQuietTime(nowMinutes(), app.quietStartMinutes, app.quietEndMinutes)

            _uiState.update {
                it.copy(
                    loading = false,
                    permissionGranted = true,
                    totalMinutes = total,
                    rows = rows,
                    diffYesterday = compare(total, yesterday),
                    diffLastWeekSameDay = compare(total, lastWeek),
                    goals = goals,
                    intentionText = app.intentionText,
                    showCheckIn = night && todayMark == ReflectionMark.NONE,
                    todayReflection = todayMark,
                )
            }
        }
    }

    fun reflect(mark: ReflectionMark) {
        if (mark == ReflectionMark.NONE) return
        viewModelScope.launch {
            reflections.record(today(), mark)
            refresh()
        }
    }

    private companion object {
        const val TICK_MS = 30_000L
    }

    init {
        // 初回だけは即座に埋める(以降の更新は tickWhileVisible が担う)
        refresh()
    }
}
