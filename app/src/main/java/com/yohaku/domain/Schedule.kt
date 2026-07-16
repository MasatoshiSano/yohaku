package com.yohaku.domain

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime

/** 週の起点は月曜固定。 */
val WEEK_START: DayOfWeek = DayOfWeek.MONDAY

/** dateが属する週の月曜のepochDay。 */
fun weekStartEpochDay(epochDay: Long): Long {
    val date = LocalDate.ofEpochDay(epochDay)
    val shift = ((date.dayOfWeek.value - WEEK_START.value) + 7) % 7
    return date.minusDays(shift.toLong()).toEpochDay()
}

/**
 * 現在時刻(分)が静かな時間帯に入るか。start>endは翌日への跨ぎ(例: 22:00〜7:00)。
 */
fun isQuietTime(nowMinutes: Int, quietStart: Int, quietEnd: Int): Boolean =
    if (quietStart <= quietEnd) {
        nowMinutes in quietStart until quietEnd
    } else {
        nowMinutes >= quietStart || nowMinutes < quietEnd
    }

/** LocalTimeを0:00からの分に変換。 */
fun LocalTime.toMinutesOfDay(): Int = hour * 60 + minute
