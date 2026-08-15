package com.yohaku.ui.today

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.yohaku.data.AppSettings
import com.yohaku.data.ReflectionMark
import com.yohaku.fake.FakeGoalRepository
import com.yohaku.fake.FakeReflectionRepository
import com.yohaku.fake.FakeSettingsRepository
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
class TodayViewModelTest {

    private val usage = FakeUsageRepository()
    private val goals = FakeGoalRepository()
    private val reflections = FakeReflectionRepository()
    private var settings = FakeSettingsRepository()

    private var todayDay = 20_000L
    private var nowMin = 12 * 60  // 昼。静かな時間帯(既定22:00-7:00)の外

    private var vm: TodayViewModel? = null

    @BeforeEach
    fun setup() {
        // init の無限ポーリングを止めずに1周だけ走らせたいので Unconfined
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @AfterEach
    fun teardown() {
        // ポーリングループを止めてからでないとスケジューラが空にならない
        vm?.let { (it as ViewModel).viewModelScope.cancel() }
        vm = null
        Dispatchers.resetMain()
    }

    private fun create(): TodayViewModel =
        TodayViewModel(usage, goals, settings, reflections, { todayDay }, { nowMin })
            .also { vm = it }

    @Test
    fun `権限が無ければ計測せず権限なしを伝える`() = runTest {
        usage.permission = false
        val state = create().uiState.value

        assertFalse(state.loading)
        assertFalse(state.permissionGranted)
        assertTrue(state.rows.isEmpty())
    }

    @Test
    fun `ライブ集計から行と合計を組み立てる`() = runTest {
        usage.byDay[todayDay] = mapOf("com.a" to 30, "com.b" to 12)
        usage.labels["com.a"] = "エー"
        val state = create().uiState.value

        assertTrue(state.permissionGranted)
        assertEquals(42, state.totalMinutes)
        // 多い順
        assertEquals(listOf("com.a", "com.b"), state.rows.map { it.packageName })
        assertEquals("エー", state.rows.first().label)
    }

    @Test
    fun `同じ日のうちは表示が後戻りしない`() {
        // UsageEventsの再集計で値が一時的に減っても、きょうの表示は減らさない(単調ガード)
        runTest {
            var live = mapOf("com.a" to 100)
            usage.liveOverride = { live }
            val v = create()
            assertEquals(100, v.uiState.value.totalMinutes)

            live = mapOf("com.a" to 40)
            v.refresh()
            assertEquals(100, v.uiState.value.totalMinutes)
        }
    }

    @Test
    fun `日が変われば単調ガードはリセットされる`() = runTest {
        var live = mapOf("com.a" to 100)
        usage.liveOverride = { live }
        val v = create()
        assertEquals(100, v.uiState.value.totalMinutes)

        todayDay += 1
        live = mapOf("com.a" to 5)
        v.refresh()
        assertEquals(5, v.uiState.value.totalMinutes)
    }

    @Test
    fun `静かな時間帯で未申告ならチェックインを出す`() = runTest {
        nowMin = 23 * 60
        val state = create().uiState.value

        assertTrue(state.showCheckIn)
        assertEquals(ReflectionMark.NONE, state.todayReflection)
    }

    @Test
    fun `申告済みならチェックインを出さず印を表示する`() = runTest {
        nowMin = 23 * 60
        reflections.marks[todayDay] = ReflectionMark.GOOD
        val state = create().uiState.value

        assertFalse(state.showCheckIn)
        assertEquals(ReflectionMark.GOOD, state.todayReflection)
    }

    @Test
    fun `昼間はチェックインを出さない`() = runTest {
        nowMin = 12 * 60
        assertFalse(create().uiState.value.showCheckIn)
    }

    @Test
    fun `申告はReflectionRepositoryに記録され即座に反映される`() = runTest {
        nowMin = 23 * 60
        val v = create()
        assertTrue(v.uiState.value.showCheckIn)

        v.reflect(ReflectionMark.MIXED)

        assertEquals(ReflectionMark.MIXED, reflections.marks[todayDay])
        assertEquals(ReflectionMark.MIXED, v.uiState.value.todayReflection)
        assertFalse(v.uiState.value.showCheckIn)
    }

    @Test
    fun `NONEの申告は記録しない`() = runTest {
        val v = create()
        v.reflect(ReflectionMark.NONE)
        assertTrue(reflections.marks.isEmpty())
    }

    @Test
    fun `ありたい姿がきょうに添えられる`() = runTest {
        settings = FakeSettingsRepository(AppSettings(intentionText = "夜は、あなたの隣で過ごしたい"))
        assertEquals("夜は、あなたの隣で過ごしたい", create().uiState.value.intentionText)
    }

    @Test
    fun `昨日と先週同日との比較を出す`() = runTest {
        usage.byDay[todayDay] = mapOf("com.a" to 60)
        usage.byDay[todayDay - 1] = mapOf("com.a" to 90)
        usage.byDay[todayDay - 7] = mapOf("com.a" to 30)
        val state = create().uiState.value

        // 昨日より30分すくない
        assertEquals(30, state.diffYesterday?.diffMinutes)
        // 先週同日より30分おおい
        assertEquals(30, state.diffLastWeekSameDay?.diffMinutes)
    }
}
