package com.yohaku.ui.history

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yohaku.AppGraph
import com.yohaku.data.UsageRepository
import com.yohaku.domain.Comparison
import com.yohaku.domain.DayTotal
import com.yohaku.domain.weekStartEpochDay
import com.yohaku.domain.weekTotalMinutes
import com.yohaku.domain.weeklySummary
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** ふりかえりの1日分の棒。missing=記録なし(0と区別。design.md §4)。 */
data class DayBar(
    val epochDay: Long,
    val minutes: Int,
    val missing: Boolean,
    val isToday: Boolean,
    val isFuture: Boolean,
)

data class HistoryUiState(
    val loading: Boolean = true,
    val weekStartDay: Long = 0,
    val bars: List<DayBar> = emptyList(),
    val weekTotalMinutes: Int = 0,
    val summary: Comparison? = null,
    val isThisWeek: Boolean = true,
    val canGoPrev: Boolean = false,
    val canGoNext: Boolean = false,
)

/**
 * ふりかえり画面のViewModel。週単位で表示し、当日はライブ集計で補完。
 *
 * 全期間を誰でも遡れる(ADR-0001)。下限は記録のある最古の日で、
 * 「データが存在するか」だけが境界になる。課金による表示制御は行わない。
 */
@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModel @JvmOverloads constructor(
    private val usage: UsageRepository = AppGraph.usage,
    private val today: () -> Long = AppGraph::todayEpochDay,
) : ViewModel() {

    private val _ui = MutableStateFlow(HistoryUiState())
    val ui: StateFlow<HistoryUiState> = _ui.asStateFlow()

    /** 今週=0。負で過去へ。 */
    private val offset = MutableStateFlow(0)

    init {
        viewModelScope.launch {
            offset
                .flatMapLatest { o ->
                    val ws = weekStartEpochDay(today()) + o * 7L
                    // 前週比のため先週分もまとめて取得
                    usage.observeRangeTotals(ws - 7, ws + 6).map { totals -> totals to (o to ws) }
                }
                .collect { (totals, meta) ->
                    val (o, ws) = meta
                    val todayDay = today()
                    val liveToday = if (usage.hasPermission()) usage.liveTodayMinutes(todayDay).values.sum() else 0

                    val bars = (0..6).map { i ->
                        val d = ws + i
                        when {
                            d > todayDay -> DayBar(d, 0, missing = false, isToday = false, isFuture = true)
                            d == todayDay -> DayBar(d, maxOf(liveToday, totals[d] ?: 0), false, isToday = true, false)
                            else -> {
                                val m = totals[d]
                                if (m == null) DayBar(d, 0, missing = true, false, false)
                                else DayBar(d, m, false, false, false)
                            }
                        }
                    }
                    val thisWeek = bars.map { DayTotal(it.epochDay, it.minutes, it.missing) }
                    val lastWeek = (0..6).map { i ->
                        val d = ws - 7 + i
                        val m = totals[d]
                        DayTotal(d, m ?: 0, missing = m == null && d < todayDay)
                    }
                    val hasLastWeek = lastWeek.any { !it.missing && it.minutes > 0 }

                    // 記録のある最古の日を含む週より前へは進めない(それ以前は空週しか無い)
                    val earliest = usage.earliestRecordedDay()
                    val canGoPrev = earliest != null && weekStartEpochDay(earliest) < ws

                    _ui.update {
                        it.copy(
                            loading = false,
                            weekStartDay = ws,
                            bars = bars,
                            weekTotalMinutes = weekTotalMinutes(thisWeek),
                            summary = if (hasLastWeek) weeklySummary(thisWeek, lastWeek) else null,
                            isThisWeek = o == 0,
                            canGoPrev = canGoPrev,
                            canGoNext = o < 0,
                        )
                    }
                }
        }
    }

    fun prevWeek() {
        if (_ui.value.canGoPrev) offset.update { it - 1 }
    }

    fun nextWeek() {
        if (_ui.value.canGoNext) offset.update { it + 1 }
    }
}
