package com.yohaku.data.db

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase

@Database(
    entities = [
        UsageDayEntity::class,
        AppMetaEntity::class,
        GoalEntity::class,
        NudgeLogEntity::class,
    ],
    version = 1,
    exportSchema = true,
)
abstract class YohakuDatabase : RoomDatabase() {
    abstract fun usageDao(): UsageDao
    abstract fun appMetaDao(): AppMetaDao
    abstract fun goalDao(): GoalDao
    abstract fun nudgeDao(): NudgeDao
    abstract fun transactionDao(): TransactionDao

    companion object {
        fun build(context: Context): YohakuDatabase =
            Room.databaseBuilder(context, YohakuDatabase::class.java, "yohaku.db").build()
    }
}
