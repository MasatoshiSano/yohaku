package com.yohaku.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

@Database(
    entities = [
        UsageDayEntity::class,
        AppMetaEntity::class,
        GoalEntity::class,
        NudgeLogEntity::class,
        ReflectionEntity::class,
    ],
    version = 2,
    exportSchema = true,
)
abstract class YohakuDatabase : RoomDatabase() {
    abstract fun usageDao(): UsageDao
    abstract fun appMetaDao(): AppMetaDao
    abstract fun goalDao(): GoalDao
    abstract fun nudgeDao(): NudgeDao
    abstract fun reflectionDao(): ReflectionDao

    companion object {
        /**
         * v2: 夜の自己申告(reflections)を追加。物語ふりかえりが日々を数えるために必要。
         * 破壊的マイグレーションは使わない — 記録はユーザーのものなので消さない。
         */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(db: SupportSQLiteDatabase) {
                db.execSQL(
                    "CREATE TABLE IF NOT EXISTS `reflections` (" +
                        "`epochDay` INTEGER NOT NULL, " +
                        "`good` INTEGER NOT NULL, " +
                        "`recordedAt` INTEGER NOT NULL, " +
                        "PRIMARY KEY(`epochDay`))",
                )
            }
        }

        fun build(context: Context): YohakuDatabase =
            Room.databaseBuilder(context, YohakuDatabase::class.java, "yohaku.db")
                .addMigrations(MIGRATION_1_2)
                .build()
    }
}
