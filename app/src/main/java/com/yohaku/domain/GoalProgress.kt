package com.yohaku.domain

/** 目標の種別。DBに保存されるコード値なので変更禁止。 */
object GoalType {
    const val TOTAL = 0       // 1日の合計時間の上限
    const val PER_APP = 1     // 特定アプリの上限
}

/** 無料版の目標数上限(FR-3-2)。 */
const val FREE_GOAL_LIMIT = 2

/** ナッジを送るしきい値(%)。 */
val NUDGE_LEVELS = listOf(80, 100)

data class Goal(
    val id: Long,
    val type: Int,
    val packageName: String?,   // PER_APPのみ
    val limitMinutes: Int,
    val enabled: Boolean,
)

data class GoalProgress(val goal: Goal, val usedMinutes: Int, val ratio: Float)

/**
 * 目標を有効化(新規追加・再有効化)できるか。一次判定はViewModel、最終防御はRepositoryの二層(design.md §3)。
 */
fun canAddGoal(activeCount: Int, isPro: Boolean): Boolean =
    isPro || activeCount < FREE_GOAL_LIMIT

/**
 * 各目標の進捗。usageByPackageMinutes は当日のアプリ別使用分数。
 * TOTAL は全アプリ合算、PER_APP は該当パッケージのみ。
 */
fun goalProgress(goals: List<Goal>, usageByPackageMinutes: Map<String, Int>): List<GoalProgress> {
    val total = usageByPackageMinutes.values.sum()
    return goals.filter { it.enabled }.map { goal ->
        val used = when (goal.type) {
            GoalType.TOTAL -> total
            GoalType.PER_APP -> usageByPackageMinutes[goal.packageName] ?: 0
            else -> 0
        }
        val ratio = if (goal.limitMinutes > 0) used.toFloat() / goal.limitMinutes else 0f
        GoalProgress(goal, used, ratio)
    }
}

/**
 * 送るべきナッジのレベル。既送信レベルを除き、到達済みのうち最高レベルのみを返す(critic Minor)。
 * 例: 70%→110%と一気に跨いだら100だけ返す(80と100を同時に送らない)。
 */
fun nudgeLevelToSend(progress: GoalProgress, alreadySent: Set<Int>): Int? {
    val pct = (progress.ratio * 100).toInt()
    return NUDGE_LEVELS
        .filter { level -> pct >= level && level !in alreadySent }
        .maxOrNull()
}
