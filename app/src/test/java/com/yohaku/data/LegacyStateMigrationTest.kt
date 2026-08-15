package com.yohaku.data

import android.content.Context
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.longPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.test.core.app.ApplicationProvider
import com.yohaku.fake.FakeReflectionRepository
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * 旧ビルドが入った端末に上書きインストールしたときの引き継ぎ。
 *
 * 実機に残っている状態を壊さないことが目的なので、DataStoreの実ファイルに対して確かめる。
 */
@RunWith(RobolectricTestRunner::class)
class LegacyStateMigrationTest {

    private val context: Context = ApplicationProvider.getApplicationContext()
    private val reflections = FakeReflectionRepository()
    private val today = 20_000L

    private val intentionTextKey = stringPreferencesKey("intention_text")
    private val intentionSetAtKey = longPreferencesKey("intention_set_at_day")
    private val legacyDayKey = longPreferencesKey("last_reflection_day")
    private val legacyMarkKey = intPreferencesKey("last_reflection_mark")

    @Before
    fun clear() = runTest {
        context.dataStore.edit { it.clear() }
        reflections.marks.clear()
    }

    private suspend fun prefs() = context.dataStore.data.first()

    // --- 章の開始日の判定(純粋関数) ---

    @Test
    fun `願いがあり開始日が無ければ今日を章の始まりにする`() {
        assertEquals(today, intentionStartToBackfill("夜は隣で", currentSetAt = 0L, today = today))
    }

    @Test
    fun `既に開始日があれば触らない`() {
        assertNull(intentionStartToBackfill("夜は隣で", currentSetAt = 19_000L, today = today))
    }

    @Test
    fun `願いが無ければ開始日も作らない`() {
        assertNull(intentionStartToBackfill("", currentSetAt = 0L, today = today))
        assertNull(intentionStartToBackfill("   ", currentSetAt = 0L, today = today))
    }

    // --- DataStore に対する実際の引き継ぎ ---

    @Test
    fun `旧ビルドの願いに開始日が補われる`() = runTest {
        // 旧ビルドの状態: 願いはあるが intention_set_at_day を知らない
        context.dataStore.edit { it[intentionTextKey] = "夜は、あなたの隣で過ごしたい" }

        migrateLegacyState(context, reflections, today)

        assertEquals(today, prefs()[intentionSetAtKey])
    }

    @Test
    fun `最後の自己申告がRoomへ引き継がれ旧キーは消える`() = runTest {
        context.dataStore.edit {
            it[legacyDayKey] = 19_995L
            it[legacyMarkKey] = ReflectionMark.GOOD.ordinal
        }

        migrateLegacyState(context, reflections, today)

        assertEquals(ReflectionMark.GOOD, reflections.marks[19_995L])
        assertNull(prefs()[legacyDayKey])
        assertNull(prefs()[legacyMarkKey])
    }

    @Test
    fun `未回答の自己申告は引き継がない`() = runTest {
        context.dataStore.edit {
            it[legacyDayKey] = 19_995L
            it[legacyMarkKey] = ReflectionMark.NONE.ordinal
        }

        migrateLegacyState(context, reflections, today)

        assertEquals(0, reflections.marks.size)
        assertNull(prefs()[legacyDayKey])
    }

    @Test
    fun `新規インストールでは何も起きない`() = runTest {
        migrateLegacyState(context, reflections, today)

        assertNull(prefs()[intentionSetAtKey])
        assertEquals(0, reflections.marks.size)
    }

    @Test
    fun `二度実行しても壊れない`() = runTest {
        context.dataStore.edit {
            it[intentionTextKey] = "夜は隣で"
            it[legacyDayKey] = 19_995L
            it[legacyMarkKey] = ReflectionMark.MIXED.ordinal
        }

        migrateLegacyState(context, reflections, today)
        val firstSetAt = prefs()[intentionSetAtKey]
        // 2回目は別の日に起動したつもりでも、章の開始日は動かない
        migrateLegacyState(context, reflections, today + 5)

        assertEquals(firstSetAt, prefs()[intentionSetAtKey])
        assertEquals(ReflectionMark.MIXED, reflections.marks[19_995L])
    }

    @Test
    fun `他の設定は引き継ぎで壊れない`() = runTest {
        val proCachedKey = androidx.datastore.preferences.core.booleanPreferencesKey("pro_cached")
        context.dataStore.edit {
            it[intentionTextKey] = "夜は隣で"
            it[proCachedKey] = true
            it[longPreferencesKey("last_confirmed_day")] = 19_990L
        }

        migrateLegacyState(context, reflections, today)

        assertEquals(true, prefs()[proCachedKey])
        assertEquals(19_990L, prefs()[longPreferencesKey("last_confirmed_day")])
    }
}
