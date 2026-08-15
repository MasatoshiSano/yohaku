package com.yohaku.work

import android.content.Context
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.yohaku.AppGraph
import com.yohaku.R
import com.yohaku.domain.GoalType
import com.yohaku.domain.goalProgress
import com.yohaku.domain.isQuietTime
import com.yohaku.domain.nudgeLevelToSend
import com.yohaku.domain.weekStartEpochDay
import com.yohaku.ui.formatDuration
import com.yohaku.widget.WidgetUpdater
import java.time.Duration
import java.time.LocalTime

/**
 * 15分周期の計測中枢(design.md §2.4)。
 * 権限確認 → 過去日確定 → 当日全置換 → ナッジ評価 → 週次サマリー → ウィジェット更新。
 */
class UsageSyncWorker(context: Context, params: WorkerParameters) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val usage = AppGraph.usage
        if (!usage.hasPermission()) return Result.success()  // 計測のみ停止・通知しない

        val today = AppGraph.todayEpochDay()
        val settings = AppGraph.settings
        val current = settings.current()

        // 過去日の確定(critic M-2/M-3): lastConfirmed+1 〜 昨日 を古い順に
        val start = if (current.lastConfirmedEpochDay == 0L) today - RETENTION_DAYS
        else current.lastConfirmedEpochDay + 1
        var lastConfirmed = current.lastConfirmedEpochDay
        var day = start
        while (day <= today - 1) {
            // 失敗した日でカーソルを止める。以前は失敗してもlastConfirmedを進めていたため、
            // 一度でも例外が出るとその日が永久に欠測のまま固定されていた。
            if (runCatching { usage.confirmDay(day) }.isFailure) break
            lastConfirmed = day
            day++
        }
        if (lastConfirmed > current.lastConfirmedEpochDay) {
            settings.setLastConfirmedEpochDay(lastConfirmed)
        }

        // 当日集計
        runCatching { usage.syncToday(today) }

        // ナッジ評価
        evaluateNudges(today, current.quietStartMinutes, current.quietEndMinutes)

        // 週次サマリー(オプトイン)
        if (current.weeklySummaryEnabled) maybeSendWeeklySummary(today)

        WidgetUpdater.updateAll(applicationContext)
        return Result.success()
    }

    private suspend fun evaluateNudges(today: Long, quietStart: Int, quietEnd: Int) {
        val goals = AppGraph.goals.enabledGoals()
        if (goals.isEmpty()) return
        val usageMin = AppGraph.usage.dayUsageMinutes(today)
        val nowMin = LocalTime.now().let { it.hour * 60 + it.minute }
        if (isQuietTime(nowMin, quietStart, quietEnd)) return  // 静かな時間帯は送らず記録もしない

        val nudgeDao = AppGraph.db.nudgeDao()
        for (progress in goalProgress(goals, usageMin)) {
            val sent = nudgeDao.sentLevels(progress.goal.id, today).toSet()
            val level = nudgeLevelToSend(progress, sent) ?: continue
            val label = if (progress.goal.type == GoalType.PER_APP && progress.goal.packageName != null) {
                AppGraph.usage.label(progress.goal.packageName!!)
            } else {
                applicationContext.getString(R.string.nudge_total_label)
            }
            val title = applicationContext.getString(
                if (level >= 100) R.string.nudge_over_title else R.string.nudge_near_title,
            )
            val body = applicationContext.getString(R.string.nudge_body, label)
            showNotification(applicationContext, progress.goal.id.toInt(), NUDGE_CHANNEL_ID, title, body)
            nudgeDao.record(com.yohaku.data.db.NudgeLogEntity(progress.goal.id, today, level, System.currentTimeMillis()))
        }
    }

    private suspend fun maybeSendWeeklySummary(today: Long) {
        val settings = AppGraph.settings
        val current = settings.current()
        val thisWeekStart = weekStartEpochDay(today)
        // 週境界を跨いだ最初の実行 かつ 未送信
        if (thisWeekStart <= current.lastSummaryWeekStartEpochDay) return
        // 先週の合計 vs 先々週(サマリーは「先週分」を週明けに届ける)
        val lastWeekStart = thisWeekStart - 7
        val prevWeekStart = thisWeekStart - 14
        val lastTotals = AppGraph.db.usageDao().range(lastWeekStart, lastWeekStart + 6)
        val prevTotals = AppGraph.db.usageDao().range(prevWeekStart, prevWeekStart + 6)
        val lastMin = (lastTotals.sumOf { it.foregroundMs } / 60000L).toInt()
        val prevMin = (prevTotals.sumOf { it.foregroundMs } / 60000L).toInt()
        val diff = prevMin - lastMin
        val body = if (diff > 0) {
            applicationContext.getString(R.string.summary_less, formatDuration(applicationContext, diff))
        } else {
            applicationContext.getString(R.string.summary_neutral)
        }
        showNotification(
            applicationContext, WEEKLY_SUMMARY_NOTIF_ID, SUMMARY_CHANNEL_ID,
            applicationContext.getString(R.string.summary_title), body,
        )
        settings.setLastSummaryWeekStart(thisWeekStart)
    }

    companion object {
        private const val RETENTION_DAYS = 6L  // UsageEventsの保持期間を保守的に見た遡及上限
        private const val WEEKLY_SUMMARY_NOTIF_ID = 900_000
        private const val UNIQUE_NAME = "usage_sync_v1"

        /** 15分周期を登録。UPDATEでパラメータ変更を反映(critic M-7)。 */
        fun schedule(context: Context) {
            val request = PeriodicWorkRequestBuilder<UsageSyncWorker>(Duration.ofMinutes(15)).build()
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                UNIQUE_NAME,
                ExistingPeriodicWorkPolicy.UPDATE,
                request,
            )
        }
    }
}
