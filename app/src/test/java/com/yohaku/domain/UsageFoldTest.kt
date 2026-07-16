package com.yohaku.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class UsageFoldTest {

    // 基準: from=1000000, to=1000000 + 1時間(3_600_000ms)。単位は分かりやすくするため相対で扱う
    private val from = 10_000_000L
    private val hour = 3_600_000L
    private val to = from + hour
    private val min = 60_000L

    private fun resume(pkg: String, at: Long) = UsagePoint(pkg, at, PointKind.RESUME)
    private fun pause(pkg: String, at: Long) = UsagePoint(pkg, at, PointKind.PAUSE)
    private fun screenOff(at: Long) = UsagePoint("", at, PointKind.SCREEN_OFF)

    private fun fold(points: List<UsagePoint>, finalized: Boolean = false, screenOff: Boolean = true) =
        foldUsage(points, from, to, isFinalized = finalized, hasScreenOff = screenOff)

    @Test
    fun `単純なRESUME-PAUSEで前面時間を計上`() {
        val r = fold(listOf(resume("a", from + 5 * min), pause("a", from + 15 * min)))
        assertEquals(mapOf("a" to 10 * min), r)
    }

    @Test
    fun `窓開始をまたぐセッションはfromからシードされる(C-2)`() {
        // RESUMEはfromの30分前(ルックバック内)、PAUSEはfrom後10分
        val r = fold(listOf(resume("a", from - 30 * min), pause("a", from + 10 * min)))
        assertEquals(mapOf("a" to 10 * min), r) // fromからの10分のみ計上(それ以前はクランプ)
    }

    @Test
    fun `窓開始前にRESUMEしPAUSE未到来で当日継続中はtoまで計上`() {
        val r = fold(listOf(resume("a", from - 30 * min)), finalized = false)
        assertEquals(mapOf("a" to hour), r) // from..to の全体
    }

    @Test
    fun `RESUME交錯は後勝ち(前セッションを暗黙クローズ)`() {
        val r = fold(
            listOf(
                resume("a", from),
                resume("b", from + 20 * min), // aを20分で暗黙クローズ、b開始
                pause("b", from + 30 * min),
            ),
        )
        assertEquals(mapOf("a" to 20 * min, "b" to 10 * min), r)
    }

    @Test
    fun `SCREEN_OFFで全セッションをクローズ`() {
        val r = fold(
            listOf(
                resume("a", from + 5 * min),
                screenOff(from + 25 * min),
                // 画面消灯後は誰も前面でない
            ),
        )
        assertEquals(mapOf("a" to 20 * min), r)
    }

    @Test
    fun `過去日確定でPAUSE喪失セッションは最後のイベント+5分で打ち切り(M-1)`() {
        // 最後のイベントはfrom+10分のRESUME。確定なので +5分 = from+15分で打ち切り
        val r = fold(listOf(resume("a", from + 10 * min)), finalized = true)
        assertEquals(mapOf("a" to 5 * min), r)
    }

    @Test
    fun `当日の未クローズはto(now)まで伸びる`() {
        val r = fold(listOf(resume("a", from + 10 * min)), finalized = false)
        assertEquals(mapOf("a" to 50 * min), r)
    }

    @Test
    fun `クリーンな長時間セッションは上限で切られない(N-1)`() {
        // 4時間の窓で、PAUSEで正しく閉じた3.5時間セッション
        val longTo = from + 4 * hour
        val r = foldUsage(
            listOf(resume("a", from), pause("a", from + (7 * hour) / 2)), // 3.5h
            from, longTo, isFinalized = false, hasScreenOff = true,
        )
        assertEquals(mapOf("a" to (7 * hour) / 2), r) // 3.5h全量(切られない)
    }

    @Test
    fun `SCREEN_OFF非対応端末では未クローズセッションが3時間で打ち切り(API26-27)`() {
        val longTo = from + 5 * hour
        val r = foldUsage(
            listOf(resume("a", from)), // PAUSEもSCREEN_OFFも来ない放置
            from, longTo, isFinalized = false, hasScreenOff = false,
        )
        assertEquals(mapOf("a" to OPEN_SESSION_CAP_MS), r) // 3時間で打ち切り
    }

    @Test
    fun `SCREEN_OFF対応端末では未クローズでも上限なし`() {
        val longTo = from + 5 * hour
        val r = foldUsage(
            listOf(resume("a", from)),
            from, longTo, isFinalized = false, hasScreenOff = true,
        )
        assertEquals(mapOf("a" to 5 * hour), r)
    }

    @Test
    fun `孤立PAUSE(対応RESUMEなし)は無視`() {
        val r = fold(listOf(pause("a", from + 10 * min)))
        assertEquals(emptyMap<String, Long>(), r)
    }

    @Test
    fun `同一パッケージのRESUME重複は開始点を維持`() {
        val r = fold(
            listOf(
                resume("a", from + 5 * min),
                resume("a", from + 8 * min), // 重複。開始はfrom+5のまま
                pause("a", from + 15 * min),
            ),
        )
        assertEquals(mapOf("a" to 10 * min), r)
    }

    @Test
    fun `逆順タイムスタンプでも内部ソートで正しく計上`() {
        val r = fold(listOf(pause("a", from + 15 * min), resume("a", from + 5 * min)))
        assertEquals(mapOf("a" to 10 * min), r)
    }

    @Test
    fun `複数アプリの合算`() {
        val r = fold(
            listOf(
                resume("a", from), pause("a", from + 10 * min),
                resume("b", from + 10 * min), pause("b", from + 40 * min),
                resume("a", from + 40 * min), pause("a", from + 45 * min),
            ),
        )
        assertEquals(mapOf("a" to 15 * min, "b" to 30 * min), r)
    }

    @Test
    fun `空イベントは空マップ`() {
        assertTrue(fold(emptyList()).isEmpty())
    }

    @Test
    fun `to以降のイベントはクランプされ計上されない`() {
        val r = fold(listOf(resume("a", to - 5 * min), pause("a", to + 100 * min)))
        assertEquals(mapOf("a" to 5 * min), r)
    }
}
