package com.yohaku.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test
import java.time.LocalDate

class ScheduleTest {

    private fun ed(iso: String) = LocalDate.parse(iso).toEpochDay()

    @Test
    fun `週起点は月曜`() {
        // 2026-07-16は木曜 → その週の月曜は2026-07-13
        assertEquals(ed("2026-07-13"), weekStartEpochDay(ed("2026-07-16")))
        assertEquals(ed("2026-07-13"), weekStartEpochDay(ed("2026-07-13"))) // 月曜自身
        assertEquals(ed("2026-07-13"), weekStartEpochDay(ed("2026-07-19"))) // 日曜
    }

    @Test
    fun `静かな時間帯 - 日中の通常レンジ`() {
        // 9:00〜17:00 のような跨がないレンジ
        assertTrue(isQuietTime(10 * 60, 9 * 60, 17 * 60))
        assertFalse(isQuietTime(8 * 60, 9 * 60, 17 * 60))
        assertFalse(isQuietTime(17 * 60, 9 * 60, 17 * 60)) // 終了は排他
    }

    @Test
    fun `静かな時間帯 - 夜間の跨ぎレンジ(22時-7時)`() {
        assertTrue(isQuietTime(23 * 60, 22 * 60, 7 * 60))  // 23:00
        assertTrue(isQuietTime(2 * 60, 22 * 60, 7 * 60))   // 深夜2:00
        assertTrue(isQuietTime(22 * 60, 22 * 60, 7 * 60))  // 開始は含む
        assertFalse(isQuietTime(7 * 60, 22 * 60, 7 * 60))  // 終了は排他
        assertFalse(isQuietTime(12 * 60, 22 * 60, 7 * 60)) // 昼は静かでない
    }
}
