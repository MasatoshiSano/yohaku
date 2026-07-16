package com.yohaku.domain

import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Assertions.assertFalse
import org.junit.jupiter.api.Assertions.assertNull
import org.junit.jupiter.api.Assertions.assertTrue
import org.junit.jupiter.api.Test

class GoalProgressTest {

    private fun total(limit: Int) = Goal(1, GoalType.TOTAL, null, limit, true)
    private fun perApp(pkg: String, limit: Int) = Goal(2, GoalType.PER_APP, pkg, limit, true)

    @Test
    fun `合計目標は全アプリ合算で進捗`() {
        val r = goalProgress(listOf(total(120)), mapOf("a" to 30, "b" to 30))
        assertEquals(60, r.single().usedMinutes)
        assertEquals(0.5f, r.single().ratio)
    }

    @Test
    fun `アプリ別目標は該当パッケージのみ`() {
        val r = goalProgress(listOf(perApp("sns", 60)), mapOf("sns" to 45, "other" to 100))
        assertEquals(45, r.single().usedMinutes)
        assertEquals(0.75f, r.single().ratio)
    }

    @Test
    fun `無効な目標は除外`() {
        val disabled = Goal(3, GoalType.TOTAL, null, 60, false)
        assertTrue(goalProgress(listOf(disabled), mapOf("a" to 30)).isEmpty())
    }

    @Test
    fun `無料枠は2個まで`() {
        assertTrue(canAddGoal(0, false))
        assertTrue(canAddGoal(1, false))
        assertFalse(canAddGoal(2, false))
        assertTrue(canAddGoal(2, true)) // Proは無制限
    }

    @Test
    fun `ナッジは到達した最高レベルのみ`() {
        val p = GoalProgress(total(60), usedMinutes = 66, ratio = 1.1f) // 110%
        assertEquals(100, nudgeLevelToSend(p, alreadySent = emptySet()))
    }

    @Test
    fun `80パーセント到達で80を送る`() {
        val p = GoalProgress(total(60), usedMinutes = 48, ratio = 0.8f)
        assertEquals(80, nudgeLevelToSend(p, alreadySent = emptySet()))
    }

    @Test
    fun `80送信済みなら100到達時に100のみ`() {
        val p = GoalProgress(total(60), usedMinutes = 60, ratio = 1.0f)
        assertEquals(100, nudgeLevelToSend(p, alreadySent = setOf(80)))
    }

    @Test
    fun `全レベル送信済みならnull`() {
        val p = GoalProgress(total(60), usedMinutes = 90, ratio = 1.5f)
        assertNull(nudgeLevelToSend(p, alreadySent = setOf(80, 100)))
    }

    @Test
    fun `未到達ならnull`() {
        val p = GoalProgress(total(60), usedMinutes = 30, ratio = 0.5f)
        assertNull(nudgeLevelToSend(p, alreadySent = emptySet()))
    }
}
