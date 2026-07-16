package com.yohaku.domain

/** 使用状況イベントの1点(UsageEventsから変換したもの)。 */
data class UsagePoint(val packageName: String, val timestamp: Long, val kind: PointKind)

enum class PointKind {
    RESUME,          // アプリが前面に(ACTIVITY_RESUMED / MOVE_TO_FOREGROUND)
    PAUSE,           // アプリが背面に(ACTIVITY_PAUSED / MOVE_TO_BACKGROUND)
    SCREEN_OFF,      // 画面消灯(API 28+のSCREEN_NON_INTERACTIVE)
    DEVICE_BOUNDARY, // 端末シャットダウン/起動(API 31+)
}

/** 未クローズ当日セッションに上限が効く(SCREEN_OFFの無い)APIレベルのバックストップ。 */
const val OPEN_SESSION_CAP_MS: Long = 3 * 60 * 60 * 1000L

/** 過去日確定時、PAUSE無しで閉じたセッションを最後のイベントから何ms先まで許容するか。 */
const val FINALIZE_TAIL_MS: Long = 5 * 60 * 1000L

/**
 * イベント列をアプリ別の前面時間(ms)に畳み込む純粋関数。契約は design.md §2.2:
 *
 * 1. RESUMEで開始、同一パッケージのPAUSEで確定
 * 2. 窓開始前(ルックバック内)にRESUMEしPAUSE未到来のアプリはfromから前面としてシード
 * 3. 複数アプリのRESUME交錯は後勝ち(前セッションを暗黙クローズ)
 * 4. SCREEN_OFF / DEVICE_BOUNDARYで全セッションをクローズ
 * 5. 未クローズセッションの終端:
 *    - 当日(isFinalized=false): to まで
 *    - 過去日確定(isFinalized=true): min(to, 最後のイベント時刻 + FINALIZE_TAIL_MS)
 * 6. セッション上限(critic N-1):
 *    - 明示クローズ(PAUSE/SCREEN_OFF/DEVICE_BOUNDARY)には上限を適用しない
 *    - 未クローズのまま伸びる当日セッションのみ、hasScreenOff=false(API 26-27)のとき
 *      OPEN_SESSION_CAP_MS で打ち切る
 * 7. 逆順・負値タイムスタンプ、対応RESUMEの無いPAUSEは無視
 *
 * @param hasScreenOff この端末がSCREEN_OFFイベントを供給するか(API 28+)。falseなら開放セッションに上限
 */
fun foldUsage(
    points: List<UsagePoint>,
    fromMillis: Long,
    toMillis: Long,
    isFinalized: Boolean,
    hasScreenOff: Boolean,
): Map<String, Long> {
    if (toMillis <= fromMillis) return emptyMap()
    val sorted = points.sortedBy { it.timestamp }
    val totals = HashMap<String, Long>()

    // 現在前面のセッション(交錯は後勝ちのため1つに保つ)
    var openPkg: String? = null
    var openStart = 0L

    fun clamp(t: Long): Long = t.coerceIn(fromMillis, toMillis)

    fun closeOpen(endRaw: Long, explicit: Boolean) {
        val pkg = openPkg ?: return
        var end = clamp(endRaw)
        val start = openStart
        if (!explicit && !hasScreenOff && end - start > OPEN_SESSION_CAP_MS) {
            end = start + OPEN_SESSION_CAP_MS
        }
        val dur = end - start
        if (dur > 0) totals[pkg] = (totals[pkg] ?: 0L) + dur
        openPkg = null
    }

    for (p in sorted) {
        when (p.kind) {
            PointKind.RESUME -> {
                // 交錯: 別アプリが前面なら暗黙クローズ(明示扱いしない=上限対象)
                if (openPkg != null && openPkg != p.packageName) closeOpen(p.timestamp, explicit = false)
                if (openPkg == null) {
                    openPkg = p.packageName
                    openStart = clamp(p.timestamp)
                }
                // 同一パッケージのRESUME重複は無視(開始点は維持)
            }
            PointKind.PAUSE -> {
                if (openPkg == p.packageName) closeOpen(p.timestamp, explicit = true)
                // 対応RESUMEの無いPAUSE(シード無し)は無視
            }
            PointKind.SCREEN_OFF, PointKind.DEVICE_BOUNDARY -> {
                closeOpen(p.timestamp, explicit = true)
            }
        }
    }

    // 窓終端まで開いたまま
    if (openPkg != null) {
        val end = if (isFinalized) {
            val lastTs = sorted.lastOrNull()?.timestamp ?: toMillis
            minOf(toMillis, lastTs + FINALIZE_TAIL_MS)
        } else {
            toMillis
        }
        closeOpen(end, explicit = isFinalized)
    }

    return totals.filterValues { it > 0 }
}
