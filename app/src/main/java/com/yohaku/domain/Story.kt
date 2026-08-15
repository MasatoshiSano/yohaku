package com.yohaku.domain

/** 夜の自己申告1日分。good=○ / それ以外=△。 */
data class ReflectionDay(val epochDay: Long, val good: Boolean)

/** 物語を編むのに必要な日数。4週間。 */
const val STORY_WINDOW_DAYS = 28

/**
 * 「物語ふりかえり」の状態。
 *
 * 生の記録を隠して見せるものではなく(ADR-0001)、
 * ありたい姿・自己申告・実データを合成して初めて生まれる「意味」を表す。
 * 願いを知らないOS標準の集計には原理的に作れず、時間が経つほど内容が濃くなる。
 */
sealed interface Story {
    /** 願いが未設定。まず北極星を決めてもらう。 */
    data object NoIntention : Story

    /**
     * まだ編めない。
     * @param daysRemaining 4週間まであと何日か。0 は「日数は足りたが記録が足りない」
     */
    data class Gathering(val daysRemaining: Int) : Story

    data class Ready(
        val intentionText: String,
        /** 願いを決めてからの週数。 */
        val weeks: Int,
        /** 直近4週の ○ の日数。 */
        val goodDays: Int,
        /** 直近4週の △ の日数。 */
        val mixedDays: Int,
        /** 直近4週の1日平均(記録のある日のみで平均)。 */
        val recentAverageMinutes: Int,
        /** その前の4週の1日平均。記録が無ければ null。 */
        val previousAverageMinutes: Int?,
        /** 前期間との比較。前期間の記録が無ければ null。 */
        val change: Comparison?,
    ) : Story
}

/**
 * 物語を編む純粋関数。
 *
 * - 窓は直近 [STORY_WINDOW_DAYS] 日 = [today - 27, today]、比較対象はその前の28日
 * - 平均は「記録のある日」だけで割る。欠測日を0分として数えると、
 *   計測が止まっていた期間ほど「減った」と嘘をつくことになる
 * - ○/△ も直近の窓の中だけを数える
 *
 * @param dailyMinutes 記録のある日だけを含む epochDay -> 分
 */
fun buildStory(
    intentionText: String,
    intentionSetEpochDay: Long,
    today: Long,
    reflections: List<ReflectionDay>,
    dailyMinutes: Map<Long, Int>,
): Story {
    if (intentionText.isBlank() || intentionSetEpochDay <= 0L) return Story.NoIntention

    val daysElapsed = today - intentionSetEpochDay + 1
    if (daysElapsed < STORY_WINDOW_DAYS) {
        return Story.Gathering((STORY_WINDOW_DAYS - daysElapsed).toInt())
    }

    val recentFrom = today - (STORY_WINDOW_DAYS - 1)
    val previousFrom = recentFrom - STORY_WINDOW_DAYS
    val previousTo = recentFrom - 1

    val recentAverage = averageMinutes(dailyMinutes, recentFrom, today)
        ?: return Story.Gathering(0)  // 日数は足りたが記録が無い
    val previousAverage = averageMinutes(dailyMinutes, previousFrom, previousTo)

    val inWindow = reflections.filter { it.epochDay in recentFrom..today }

    return Story.Ready(
        intentionText = intentionText,
        weeks = (daysElapsed / 7).toInt(),
        goodDays = inWindow.count { it.good },
        mixedDays = inWindow.count { !it.good },
        recentAverageMinutes = recentAverage,
        previousAverageMinutes = previousAverage,
        change = previousAverage?.let { compare(recentAverage, it) },
    )
}

/** [from, to] のうち記録のある日だけの1日平均。記録が1日も無ければ null。 */
private fun averageMinutes(dailyMinutes: Map<Long, Int>, from: Long, to: Long): Int? {
    val values = (from..to).mapNotNull { dailyMinutes[it] }
    if (values.isEmpty()) return null
    return values.sum() / values.size
}
