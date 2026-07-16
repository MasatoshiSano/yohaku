package com.yohaku.data.db

import android.content.Context
import androidx.room.Room
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class YohakuDatabaseTest {

    private lateinit var db: YohakuDatabase

    @Before
    fun setup() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = Room.inMemoryDatabaseBuilder(context, YohakuDatabase::class.java)
            .allowMainThreadQueries()
            .build()
    }

    @After
    fun teardown() = db.close()

    private fun usage(pkg: String, day: Long, ms: Long, confirmed: Boolean = false) =
        UsageDayEntity(pkg, day, ms, updatedAt = 1L, confirmed = confirmed)

    @Test
    fun `当日の全置換はべき等で古い行を残さない`() = runTest {
        db.usageDao().replaceDay(100, listOf(usage("a", 100, 1000), usage("b", 100, 2000)))
        db.usageDao().replaceDay(100, listOf(usage("a", 100, 500)))  // bは消える

        val rows = db.usageDao().forDay(100)
        assertEquals(1, rows.size)
        assertEquals(500L, rows.single().foregroundMs)
    }

    @Test
    fun `全置換で空リストなら全削除`() = runTest {
        db.usageDao().replaceDay(100, listOf(usage("a", 100, 1000)))
        db.usageDao().replaceDay(100, emptyList())
        assertTrue(db.usageDao().forDay(100).isEmpty())
    }

    @Test
    fun `別日の行は全置換の影響を受けない`() = runTest {
        db.usageDao().insertAll(listOf(usage("a", 99, 9999, confirmed = true)))
        db.usageDao().replaceDay(100, listOf(usage("a", 100, 500)))
        assertEquals(9999L, db.usageDao().forDay(99).single().foregroundMs)
    }

    @Test
    fun `confirmedDaysは確定日のみ昇順`() = runTest {
        db.usageDao().insertAll(
            listOf(
                usage("a", 98, 100, confirmed = true),
                usage("a", 99, 100, confirmed = false),
                usage("b", 98, 100, confirmed = true),
                usage("a", 97, 100, confirmed = true),
            ),
        )
        assertEquals(listOf(97L, 98L), db.usageDao().confirmedDays())
    }

    @Test
    fun `日合計はSUM`() = runTest {
        db.usageDao().replaceDay(100, listOf(usage("a", 100, 1000), usage("b", 100, 2500)))
        assertEquals(3500L, db.usageDao().totalMsForDay(100))
    }

    @Test
    fun `nudge_logは同一キーの重複を無視`() = runTest {
        db.nudgeDao().record(NudgeLogEntity(1, 100, 80, 111))
        db.nudgeDao().record(NudgeLogEntity(1, 100, 80, 222)) // IGNORE
        assertEquals(listOf(80), db.nudgeDao().sentLevels(1, 100))
    }

    @Test
    fun `nudge pruneで古い日を削除`() = runTest {
        db.nudgeDao().record(NudgeLogEntity(1, 90, 80, 1))
        db.nudgeDao().record(NudgeLogEntity(1, 100, 80, 1))
        db.nudgeDao().pruneBefore(100)
        assertTrue(db.nudgeDao().sentLevels(1, 90).isEmpty())
        assertEquals(listOf(80), db.nudgeDao().sentLevels(1, 100))
    }

    @Test
    fun `目標のCRUDと有効数カウント`() = runTest {
        val id = db.goalDao().insert(GoalEntity(type = 0, packageName = null, limitMinutes = 120, createdAt = 1))
        assertEquals(1, db.goalDao().countEnabled())
        db.goalDao().update(db.goalDao().get(id)!!.copy(enabled = false))
        assertEquals(0, db.goalDao().countEnabled())
        db.goalDao().delete(id)
        assertEquals(null, db.goalDao().get(id))
    }

    @Test
    fun `app_metaの除外フラグ更新`() = runTest {
        db.appMetaDao().upsert(AppMetaEntity("a", "App A", lastSeenAt = 1))
        db.appMetaDao().setExcluded("a", true)
        assertTrue(db.appMetaDao().get("a")!!.excludedByUser)
    }

    @Test
    fun `observeRangeは範囲内の行を流す`() = runTest {
        db.usageDao().insertAll(
            listOf(usage("a", 100, 100), usage("a", 105, 100), usage("a", 110, 100)),
        )
        val rows = db.usageDao().observeRange(100, 108).first()
        assertEquals(2, rows.size)
    }
}
