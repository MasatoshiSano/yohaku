package com.yohaku.data

import android.app.AppOpsManager
import android.app.usage.UsageEvents
import android.app.usage.UsageStatsManager
import android.content.Context
import android.os.Build
import android.os.Process
import com.yohaku.domain.PointKind
import com.yohaku.domain.UsagePoint
import com.yohaku.domain.foldUsage

/** UsageEventsから前面時間を計測する。畳み込みは純粋関数(domain/UsageFold)に委譲。 */
interface UsageCollector {
    /**
     * [from, to) のアプリ別前面時間(ms)。窓開始をまたぐ継続セッションを計上するため、
     * 内部で [from - LOOKBACK, to] を取得して畳み込み [from, to) にクランプする(critic C-2)。
     */
    fun collect(fromMillis: Long, toMillis: Long, isFinalized: Boolean): Map<String, Long>

    /** 使用状況アクセスが実効的に有効か(許可済み+直近クエリ非空)。 */
    fun hasPermission(): Boolean
}

/** 窓開始のルックバック(design.md §2.1)。 */
private const val LOOKBACK_MS = 12L * 60 * 60 * 1000

/** この端末がSCREEN_OFFイベントを供給するか(API 28+)。 */
private val HAS_SCREEN_OFF = Build.VERSION.SDK_INT >= Build.VERSION_CODES.P

fun usageCollector(context: Context): UsageCollector = object : UsageCollector {

    private val usm = context.getSystemService(Context.USAGE_STATS_SERVICE) as UsageStatsManager
    private val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager

    override fun collect(fromMillis: Long, toMillis: Long, isFinalized: Boolean): Map<String, Long> {
        val points = queryPoints(fromMillis - LOOKBACK_MS, toMillis)
        return foldUsage(points, fromMillis, toMillis, isFinalized, HAS_SCREEN_OFF)
    }

    private fun queryPoints(start: Long, end: Long): List<UsagePoint> {
        val result = ArrayList<UsagePoint>()
        val events = usm.queryEvents(start, end)
        val ev = UsageEvents.Event()
        while (events.getNextEvent(ev)) {
            val kind = kindOf(ev.eventType) ?: continue
            // SCREEN_OFF/DEVICE_BOUNDARYはパッケージ名を持たないことがある
            val pkg = ev.packageName ?: ""
            result.add(UsagePoint(pkg, ev.timeStamp, kind))
        }
        return result
    }

    private fun kindOf(eventType: Int): PointKind? = when (eventType) {
        // MOVE_TO_FOREGROUND(=1)=ACTIVITY_RESUMED、MOVE_TO_BACKGROUND(=2)=ACTIVITY_PAUSED(整数値同一)
        UsageEvents.Event.ACTIVITY_RESUMED -> PointKind.RESUME
        UsageEvents.Event.ACTIVITY_PAUSED -> PointKind.PAUSE
        else -> when {
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P &&
                eventType == UsageEvents.Event.SCREEN_NON_INTERACTIVE -> PointKind.SCREEN_OFF
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.S &&
                (eventType == UsageEvents.Event.DEVICE_SHUTDOWN ||
                    eventType == UsageEvents.Event.DEVICE_STARTUP) -> PointKind.DEVICE_BOUNDARY
            else -> null
        }
    }

    override fun hasPermission(): Boolean {
        if (!appOpsAllowed()) return false
        // MODE_ALLOWEDでも実クエリが空を返す端末があるため、直近24hのイベント有無で実効判定(critic Minor)
        val now = System.currentTimeMillis()
        val events = usm.queryEvents(now - 24L * 60 * 60 * 1000, now)
        return events.hasNextEvent()
    }

    private fun appOpsAllowed(): Boolean {
        val mode = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            appOps.unsafeCheckOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        } else {
            @Suppress("DEPRECATION")
            appOps.checkOpNoThrow(
                AppOpsManager.OPSTR_GET_USAGE_STATS,
                Process.myUid(),
                context.packageName,
            )
        }
        return mode == AppOpsManager.MODE_ALLOWED
    }
}
