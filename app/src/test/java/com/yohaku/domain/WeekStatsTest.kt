package com.yohaku.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

class WeekStatsTest {

    private fun day(d: Long, m: Int, missing: Boolean = false) = DayTotal(d, m, missing)

    @Test
    fun `基準より少なければLESSで差は正`() {
        val c = compare(targetMinutes = 100, baselineMinutes = 160)
        assertEquals(Comparison(60, Trend.LESS), c)
    }

    @Test
    fun `基準より多ければMORE`() {
        assertEquals(Trend.MORE, compare(200, 160).trend)
    }

    @Test
    fun `同じならSAMEで差0`() {
        assertEquals(Comparison(0, Trend.SAME), compare(120, 120))
    }

    @Test
    fun `週合計は欠測日を除外`() {
        val days = listOf(day(1, 60), day(2, 30, missing = true), day(3, 90))
        assertEquals(150, weekTotalMinutes(days))
    }

    @Test
    fun `前週比サマリーは減少分をLESSで返す`() {
        val thisW = listOf(day(8, 60), day(9, 60))   // 120
        val lastW = listOf(day(1, 100), day(2, 100)) // 200
        assertEquals(Comparison(80, Trend.LESS), weeklySummary(thisW, lastW))
    }

    @Test
    fun `欠測を挟んでも合計比較が成立`() {
        val thisW = listOf(day(8, 50), day(9, 0, missing = true))  // 50
        val lastW = listOf(day(1, 50), day(2, 50))                 // 100
        assertEquals(Comparison(50, Trend.LESS), weeklySummary(thisW, lastW))
    }
}
