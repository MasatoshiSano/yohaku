package com.yohaku.ui.story

import androidx.lifecycle.viewModelScope
import com.yohaku.data.AppSettings
import com.yohaku.data.ReflectionMark
import com.yohaku.domain.Story
import com.yohaku.fake.FakeBillingRepository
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
class StoryViewModelTest {

    private val usage = FakeUsageRepository()
    private val reflections = FakeReflectionRepository()
    private val billing = FakeBillingRepository()
    private val todayDay = 20_000L

    private var vm: StoryViewModel? = null

    @BeforeEach
    fun setup() = Dispatchers.setMain(UnconfinedTestDispatcher())

    @AfterEach
    fun teardown() {
        vm?.viewModelScope?.cancel()
        vm = null
        Dispatchers.resetMain()
    }

    private fun create(settings: FakeSettingsRepository): StoryViewModel =
        StoryViewModel(usage, settings, reflections, billing, { todayDay }).also { vm = it }

    /** 願いを [daysAgo] 日前に決めた設定。 */
    private fun settledSince(daysAgo: Long) = FakeSettingsRepository(
        AppSettings(
            intentionText = "夜は、あなたの隣で過ごしたい",
            intentionSettled = true,
            intentionSetAtEpochDay = todayDay - daysAgo,
        ),
    )

    /** 直近 [days] 日を [minutes] 分で埋める。 */
    private fun fillDays(days: Int, minutes: Int) {
        usage.rangeTotals.value = (0 until days).associate { (todayDay - it) to minutes }
    }

    @Test
    fun `Proでなければ物語は開かない`() = runTest {
        fillDays(30, 100)
        val state = create(settledSince(60)).ui.value

        assertFalse(state.isPro)
        assertFalse(state.loading)
    }

    @Test
    fun `Proなら開く`() = runTest {
        billing.setPro(true)
        fillDays(30, 100)
        assertTrue(create(settledSince(60)).ui.value.isPro)
    }

    @Test
    fun `願いが無ければNoIntention`() = runTest {
        billing.setPro(true)
        val state = create(FakeSettingsRepository()).ui.value
        assertEquals(Story.NoIntention, state.story)
    }

    @Test
    fun `4週間に満たなければGathering`() = runTest {
        billing.setPro(true)
        fillDays(10, 100)
        val state = create(settledSince(9)).ui.value  // 10日目
        assertEquals(Story.Gathering(18), state.story)
    }

    @Test
    fun `4週間そろえば物語が編まれる`() = runTest {
        billing.setPro(true)
        fillDays(28, 100)
        reflections.marks[todayDay] = ReflectionMark.GOOD
        reflections.marks[todayDay - 1] = ReflectionMark.GOOD
        reflections.marks[todayDay - 2] = ReflectionMark.MIXED

        val story = create(settledSince(27)).ui.value.story as Story.Ready

        assertEquals("夜は、あなたの隣で過ごしたい", story.intentionText)
        assertEquals(4, story.weeks)
        assertEquals(2, story.goodDays)
        assertEquals(1, story.mixedDays)
        assertEquals(100, story.recentAverageMinutes)
    }

    @Test
    fun `前の4週間があれば比較が付く`() = runTest {
        billing.setPro(true)
        // 直近28日=100分、その前28日=150分
        val recent = (0 until 28).associate { (todayDay - it) to 100 }
        val previous = (28 until 56).associate { (todayDay - it) to 150 }
        usage.rangeTotals.value = recent + previous

        val story = create(settledSince(60)).ui.value.story as Story.Ready

        assertEquals(150, story.previousAverageMinutes)
        assertEquals(50, story.change?.diffMinutes)
    }

    @Test
    fun `購入したら物語が開く`() = runTest {
        fillDays(28, 100)
        val v = create(settledSince(27))
        assertFalse(v.ui.value.isPro)

        billing.setPro(true)

        assertTrue(v.ui.value.isPro)
    }
}
