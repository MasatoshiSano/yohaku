package com.yohaku.domain

/** 1日の合計使用分数。missing=trueはデータ欠測(0と区別。design.md §4)。 */
data class DayTotal(val epochDay: Long, val minutes: Int, val missing: Boolean)

/** 増減の向き(色ではなくことばで表現するためドメインで判定)。 */
enum class Trend { LESS, MORE, SAME }

data class Comparison(val diffMinutes: Int, val trend: Trend)

/** a(対象) と b(基準) の比較。diffは「基準より何分少ないか」で正=少ない。 */
fun compare(targetMinutes: Int, baselineMinutes: Int): Comparison {
    val diff = baselineMinutes - targetMinutes
    val trend = when {
        diff > 0 -> Trend.LESS
        diff < 0 -> Trend.MORE
        else -> Trend.SAME
    }
    return Comparison(kotlin.math.abs(diff), trend)
}

/**
 * 週の合計(欠測日は除外して合算)。days は同一週の7日分を想定。
 */
fun weekTotalMinutes(days: List<DayTotal>): Int =
    days.filterNot { it.missing }.sumOf { it.minutes }

/**
 * 前週比サマリー(FR-4-3 / FR-4-4)。thisWeek と lastWeek の合計を比較。
 * 「先週より N分の余白ができました」= 減少分。欠測日は各週で除外。
 */
fun weeklySummary(thisWeek: List<DayTotal>, lastWeek: List<DayTotal>): Comparison =
    compare(weekTotalMinutes(thisWeek), weekTotalMinutes(lastWeek))
