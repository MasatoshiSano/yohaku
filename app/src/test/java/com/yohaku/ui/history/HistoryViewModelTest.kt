package com.yohaku.ui.history

import androidx.lifecycle.viewModelScope
import com.yohaku.domain.weekStartEpochDay
import com.yohaku.fake.FakeUsageRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import org.junit.jupiter.api.AfterEach
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.BeforeEach
import org.junit.jupiter.api.Test

@OptIn(ExperimentalCoroutinesApi::class)
class HistoryViewModelTest {

    private val usage = FakeUsageRepository()
    private val todayDay = 20_000L
    private val thisWeekStart = weekStartEpochDay(todayDay)

    private var vm: HistoryViewModel? = null

    @BeforeEach
    fun setup() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun teardown() {
        vm?.viewModelScope?.cancel()
        vm = null
        Dispatchers.resetMain()
    }

    private fun create(): HistoryViewModel =
        HistoryViewModel(usage, { todayDay }).also { vm = it }

    @Test
    fun `Proでなくても記録があれば前の週へ遡れる`() = runTest {
        // ADR-0001: 期間ロックは撤廃。境界は「データがあるか」だけ
        usage.earliest = thisWeekStart - 30
        usage.rangeTotals.value = mapOf(todayDay to 60)

        assertTrue(create().ui.value.canGoPrev)
    }

    @Test
    fun `記録が一日も無ければ遡れない`() = runTest {
        usage.earliest = null
        assertFalse(create().ui.value.canGoPrev)
    }

    @Test
    fun `記録のある最古の週より前へは遡れない`() = runTest {
        // 最古の記録が今週 -> それより前に見るものは無い
        usage.earliest = todayDay
        assertFalse(create().ui.value.canGoPrev)
    }

    @Test
    fun `今週では次の週へ進めない`() = runTest {
        assertFalse(create().ui.value.canGoNext)
    }

    @Test
    fun `前の週へ移ると次の週へ戻れるようになる`() = runTest {
        usage.earliest = thisWeekStart - 30
        val v = create()
        v.prevWeek()

        assertTrue(v.ui.value.canGoNext)
        assertFalse(v.ui.value.isThisWeek)
        assertEquals(thisWeekStart - 7, v.ui.value.weekStartDay)
    }

    @Test
    fun `遡れないときはprevWeekを呼んでも動かない`() = runTest {
        usage.earliest = null
        val v = create()
        v.prevWeek()
        assertEquals(thisWeekStart, v.ui.value.weekStartDay)
    }

    @Test
    fun `きょうの棒はライブ集計とDBの大きい方を使う`() = runTest {
        // DBは15分ごとの更新なので、ライブのほうが新しいことがある
        usage.rangeTotals.value = mapOf(todayDay to 40)
        usage.liveOverride = { mapOf("com.a" to 75) }

        val todayBar = create().ui.value.bars.single { it.isToday }
        assertEquals(75, todayBar.minutes)
    }

    @Test
    fun `DBのほうが大きければDBを使う`() = runTest {
        usage.rangeTotals.value = mapOf(todayDay to 90)
        usage.liveOverride = { mapOf("com.a" to 10) }

        assertEquals(90, create().ui.value.bars.single { it.isToday }.minutes)
    }

    @Test
    fun `記録の無い過去日はmissingで0と区別する`() = runTest {
        usage.rangeTotals.value = mapOf(thisWeekStart to 30)  // 週頭だけ記録あり
        val bars = create().ui.value.bars

        assertFalse(bars.first { it.epochDay == thisWeekStart }.missing)
        val others = bars.filter { it.epochDay != thisWeekStart && it.epochDay < todayDay }
        assertTrue(others.isNotEmpty())
        assertTrue(others.all { it.missing })
    }

    @Test
    fun `未来の日はisFutureで欠測扱いしない`() = runTest {
        val future = create().ui.value.bars.filter { it.epochDay > todayDay }
        assertTrue(future.all { it.isFuture && !it.missing })
    }

    @Test
    fun `週の棒はいつも7本`() = runTest {
        assertEquals(7, create().ui.value.bars.size)
    }

    @Test
    fun `権限が無ければライブ集計を混ぜない`() = runTest {
        usage.permission = false
        usage.rangeTotals.value = mapOf(todayDay to 20)
        usage.liveOverride = { mapOf("com.a" to 999) }

        assertEquals(20, create().ui.value.bars.single { it.isToday }.minutes)
    }
}
