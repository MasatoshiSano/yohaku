package com.yohaku.data.db

import android.content.Context
import androidx.room.Room
import androidx.sqlite.db.SupportSQLiteDatabase
import androidx.sqlite.db.SupportSQLiteOpenHelper
import androidx.sqlite.db.framework.FrameworkSQLiteOpenHelperFactory
import androidx.test.core.app.ApplicationProvider
import kotlinx.coroutines.test.runTest
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

/**
 * v1 -> v2 マイグレーション。
 *
 * 記録はユーザーのものなので、スキーマ変更で消してはならない。
 * fallbackToDestructiveMigration を使っていないことを実際に確かめる。
 */
@RunWith(RobolectricTestRunner::class)
class YohakuMigrationTest {

    private val dbName = "migration-test.db"
    private lateinit var context: Context

    /** schemas/1.json のcreateSqlと同一。 */
    private val v1Tables = listOf(
        "CREATE TABLE IF NOT EXISTS `usage_days` (`packageName` TEXT NOT NULL, `epochDay` INTEGER NOT NULL, " +
            "`foregroundMs` INTEGER NOT NULL, `updatedAt` INTEGER NOT NULL, `confirmed` INTEGER NOT NULL, " +
            "PRIMARY KEY(`packageName`, `epochDay`))",
        "CREATE TABLE IF NOT EXISTS `app_meta` (`packageName` TEXT NOT NULL, `label` TEXT NOT NULL, " +
            "`excludedByUser` INTEGER NOT NULL, `lastSeenAt` INTEGER NOT NULL, PRIMARY KEY(`packageName`))",
        "CREATE TABLE IF NOT EXISTS `goals` (`id` INTEGER PRIMARY KEY AUTOINCREMENT NOT NULL, " +
            "`type` INTEGER NOT NULL, `packageName` TEXT, `limitMinutes` INTEGER NOT NULL, " +
            "`enabled` INTEGER NOT NULL, `createdAt` INTEGER NOT NULL)",
        "CREATE TABLE IF NOT EXISTS `nudge_log` (`goalId` INTEGER NOT NULL, `epochDay` INTEGER NOT NULL, " +
            "`level` INTEGER NOT NULL, `sentAt` INTEGER NOT NULL, PRIMARY KEY(`goalId`, `epochDay`, `level`))",
    )

    /** schemas/1.json のidentityHash。Roomはこれを見てスキーマの同一性を判断する。 */
    private val v1Hash = "feb8da3886414fa771b15135f5896e13"

    @Before
    fun setup() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
        createV1Database()
    }

    @After
    fun teardown() {
        context.deleteDatabase(dbName)
    }

    @Test
    fun `v1のデータはv2へ移行しても残り、新しいテーブルが使える`() = runTest {
        val db = openV2()

        // 既存の記録が生き残っている
        val rows = db.usageDao().forDay(100)
        assertEquals(1, rows.size)
        assertEquals("com.example", rows.single().packageName)
        assertEquals(60_000L, rows.single().foregroundMs)

        // 目標も残っている
        assertEquals(1, db.goalDao().enabled().size)

        // v2で追加した自己申告テーブルが使える
        db.reflectionDao().upsert(ReflectionEntity(epochDay = 100, good = true, recordedAt = 1L))
        assertEquals(true, db.reflectionDao().forDay(100)?.good)

        db.close()
    }

    @Test
    fun `移行後の自己申告は範囲で読める`() = runTest {
        val db = openV2()
        db.reflectionDao().upsert(ReflectionEntity(10, good = true, recordedAt = 1L))
        db.reflectionDao().upsert(ReflectionEntity(11, good = false, recordedAt = 1L))
        db.reflectionDao().upsert(ReflectionEntity(99, good = true, recordedAt = 1L))

        val range = db.reflectionDao().range(10, 11)
        assertEquals(2, range.size)
        assertTrue(range.any { it.epochDay == 10L && it.good })
        assertTrue(range.any { it.epochDay == 11L && !it.good })

        db.close()
    }

    private fun openV2(): YohakuDatabase =
        Room.databaseBuilder(context, YohakuDatabase::class.java, dbName)
            .addMigrations(YohakuDatabase.MIGRATION_1_2)
            .allowMainThreadQueries()
            .build()

    /** Roomを介さずv1相当のファイルを作る(v1のエンティティ定義はもうコードに無いため)。 */
    private fun createV1Database() {
        val config = SupportSQLiteOpenHelper.Configuration.builder(context)
            .name(dbName)
            .callback(object : SupportSQLiteOpenHelper.Callback(1) {
                override fun onCreate(db: SupportSQLiteDatabase) {
                    v1Tables.forEach(db::execSQL)
                    db.execSQL(
                        "CREATE TABLE IF NOT EXISTS room_master_table " +
                            "(id INTEGER PRIMARY KEY, identity_hash TEXT)",
                    )
                    db.execSQL(
                        "INSERT OR REPLACE INTO room_master_table (id, identity_hash) VALUES(42, '$v1Hash')",
                    )
                    db.execSQL("INSERT INTO usage_days VALUES('com.example', 100, 60000, 1, 1)")
                    db.execSQL("INSERT INTO goals (type, packageName, limitMinutes, enabled, createdAt) VALUES(0, NULL, 120, 1, 1)")
                }

                override fun onUpgrade(db: SupportSQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit
            })
            .build()
        FrameworkSQLiteOpenHelperFactory().create(config).writableDatabase.close()
    }
}
