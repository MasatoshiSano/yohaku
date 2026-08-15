package com.yohaku.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.yohaku.AppGraph
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * 旧ビルドからの上書きインストールを実機で再現する。
 *
 * Robolectric側([com.yohaku.data.LegacyStateMigrationTest])との違いは、
 * 引き継ぎ先が本物のRoom(端末上のyohaku.db)であること。
 * 「実機に入れたら前の記録がどうなるか」を確かめるのが目的なので、こちらも要る。
 */
@RunWith(AndroidJUnit4::class)
class LegacyUpgradeInstrumentedTest {

    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext

    private val intentionTextKey = stringPreferencesKey("intention_text")
    private val intentionSetAtKey = longPreferencesKey("intention_set_at_day")
    private val legacyDayKey = longPreferencesKey("last_reflection_day")
    private val legacyMarkKey = intPreferencesKey("last_reflection_mark")

    /** 他テストと干渉しないよう、遠い日付を使う。 */
    private val legacyDay = 777_001L

    @Test
    fun 旧ビルドの願いと最後の申告が実機で引き継がれる() = runBlocking {
        val today = AppGraph.todayEpochDay()

        // 旧ビルドが残していた状態を再現(開始日は知らない)
        context.dataStore.edit {
            it[intentionTextKey] = "夜は、あなたの隣で過ごしたい"
            it.remove(intentionSetAtKey)
            it[legacyDayKey] = legacyDay
            it[legacyMarkKey] = ReflectionMark.GOOD.ordinal
        }

        migrateLegacyState(context, AppGraph.reflections, today)

        val prefs = context.dataStore.data.first()
        // 章の開始日が補われ、物語が「願い未設定」で止まらなくなる
        assertEquals(today, prefs[intentionSetAtKey])
        // 願いそのものは書き換えない
        assertEquals("夜は、あなたの隣で過ごしたい", prefs[intentionTextKey])
        // 最後の申告が本物のRoomへ移り、旧キーは残らない
        assertEquals(ReflectionMark.GOOD, AppGraph.reflections.markFor(legacyDay))
        assertNull(prefs[legacyDayKey])
        assertNull(prefs[legacyMarkKey])
    }

    @Test
    fun 引き継ぎ後に物語が読む範囲へ申告が入っている() = runBlocking {
        val today = AppGraph.todayEpochDay()
        context.dataStore.edit {
            it[legacyDayKey] = today - 3
            it[legacyMarkKey] = ReflectionMark.MIXED.ordinal
        }

        migrateLegacyState(context, AppGraph.reflections, today)

        val range = AppGraph.reflections.range(today - 27, today)
        assertEquals(1, range.count { it.epochDay == today - 3 && !it.good })
    }
}
