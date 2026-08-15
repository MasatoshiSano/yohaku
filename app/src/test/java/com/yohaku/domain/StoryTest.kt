package com.yohaku.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class StoryTest {

    private val today = 20_000L
    private val recentFrom = today - 27
    private val previousFrom = recentFrom - 28

    /** [from, to] を全日 minutes で埋めた記録。 */
    private fun days(from: Long, to: Long, minutes: Int) =
        (from..to).associateWith { minutes }

    @Test
    fun `願いが未設定なら物語は始まらない`() {
        val s = buildStory("", intentionSetEpochDay = today - 100, today, emptyList(), emptyMap())
        assertEquals(Story.NoIntention, s)
    }

    @Test
    fun `願いはあっても設定日が無ければ始まらない`() {
        val s = buildStory("夜は隣で", intentionSetEpochDay = 0L, today, emptyList(), emptyMap())
        assertEquals(Story.NoIntention, s)
    }

    @Test
    fun `4週間に満たなければ残り日数を返す`() {
        // 願いを決めて10日目(当日を含む)
        val s = buildStory("夜は隣で", today - 9, today, emptyList(), days(today - 9, today, 100))
        assertEquals(Story.Gathering(18), s)
    }

    @Test
    fun `ちょうど4週間で編める`() {
        val s = buildStory("夜は隣で", today - 27, today, emptyList(), days(recentFrom, today, 100))
        assertTrue(s is Story.Ready)
    }

    @Test
    fun `日数は足りても記録が無ければ編めない`() {
        val s = buildStory("夜は隣で", today - 60, today, emptyList(), emptyMap())
        assertEquals(Story.Gathering(0), s)
    }

    @Test
    fun `平均は記録のある日だけで割る`() {
        // 直近28日のうち2日だけ記録: 60分と120分 -> 平均90分
        val minutes = mapOf(today to 60, (today - 1) to 120)
        val s = buildStory("夜は隣で", today - 60, today, emptyList(), minutes) as Story.Ready
        assertEquals(90, s.recentAverageMinutes)
    }

    @Test
    fun `欠測日を0分として平均に含めない`() {
        // 1日だけ100分。28で割ると3分になるが、記録のある1日で割るので100分
        val s = buildStory("夜は隣で", today - 60, today, emptyList(), mapOf(today to 100)) as Story.Ready
        assertEquals(100, s.recentAverageMinutes)
    }

    @Test
    fun `前の4週に記録が無ければ比較しない`() {
        val s = buildStory("夜は隣で", today - 60, today, emptyList(), days(recentFrom, today, 100)) as Story.Ready
        assertNull(s.previousAverageMinutes)
        assertNull(s.change)
    }

    @Test
    fun `前の4週より減っていればLESSで差分を返す`() {
        val minutes = days(previousFrom, recentFrom - 1, 150) + days(recentFrom, today, 100)
        val s = buildStory("夜は隣で", today - 60, today, emptyList(), minutes) as Story.Ready
        assertEquals(150, s.previousAverageMinutes)
        assertEquals(100, s.recentAverageMinutes)
        assertEquals(Comparison(50, Trend.LESS), s.change)
    }

    @Test
    fun `前の4週より増えていればMORE`() {
        val minutes = days(previousFrom, recentFrom - 1, 80) + days(recentFrom, today, 130)
        val s = buildStory("夜は隣で", today - 60, today, emptyList(), minutes) as Story.Ready
        assertEquals(Comparison(50, Trend.MORE), s.change)
    }

    @Test
    fun `丸と三角は直近4週の中だけ数える`() {
        val reflections = listOf(
            ReflectionDay(today, good = true),
            ReflectionDay(today - 1, good = true),
            ReflectionDay(today - 2, good = false),
            ReflectionDay(recentFrom - 1, good = true),   // 窓の外
            ReflectionDay(recentFrom - 40, good = false), // 窓の外
        )
        val s = buildStory("夜は隣で", today - 60, today, reflections, days(recentFrom, today, 100)) as Story.Ready
        assertEquals(2, s.goodDays)
        assertEquals(1, s.mixedDays)
    }

    @Test
    fun `週数は願いを決めてからの経過で数える`() {
        val s = buildStory("夜は隣で", today - 62, today, emptyList(), days(recentFrom, today, 100)) as Story.Ready
        assertEquals(9, s.weeks) // 63日 = 9週
    }
}
