package com.yohaku.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Transaction
import androidx.room.Update
import kotlinx.coroutines.flow.Flow

@Dao
interface UsageDao {
    @Query("SELECT * FROM usage_days WHERE epochDay = :day")
    suspend fun forDay(day: Long): List<UsageDayEntity>

    @Query("SELECT * FROM usage_days WHERE epochDay BETWEEN :fromDay AND :toDay")
    fun observeRange(fromDay: Long, toDay: Long): Flow<List<UsageDayEntity>>

    @Query("SELECT * FROM usage_days WHERE epochDay BETWEEN :fromDay AND :toDay")
    suspend fun range(fromDay: Long, toDay: Long): List<UsageDayEntity>

    @Query("SELECT COALESCE(SUM(foregroundMs),0) FROM usage_days WHERE epochDay = :day")
    suspend fun totalMsForDay(day: Long): Long

    @Query("SELECT DISTINCT epochDay FROM usage_days WHERE confirmed = 1 ORDER BY epochDay")
    suspend fun confirmedDays(): List<Long>

    /** 記録のある最古の日。ふりかえりを遡れる下限になる(ADR-0001)。記録が無ければnull。 */
    @Query("SELECT MIN(epochDay) FROM usage_days")
    suspend fun earliestDay(): Long?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertAll(rows: List<UsageDayEntity>)

    @Query("DELETE FROM usage_days WHERE epochDay = :day")
    suspend fun deleteDay(day: Long)

    /** 当日の全置換(中間の空状態をFlowに漏らさないため単一トランザクション。critic M-4)。 */
    @Transaction
    suspend fun replaceDay(day: Long, rows: List<UsageDayEntity>) {
        deleteDay(day)
        if (rows.isNotEmpty()) insertAll(rows)
    }

    @Query("SELECT * FROM usage_days")
    suspend fun all(): List<UsageDayEntity>
}

@Dao
interface AppMetaDao {
    @Query("SELECT * FROM app_meta")
    fun observeAll(): Flow<List<AppMetaEntity>>

    @Query("SELECT * FROM app_meta")
    suspend fun all(): List<AppMetaEntity>

    @Query("SELECT * FROM app_meta WHERE packageName = :pkg")
    suspend fun get(pkg: String): AppMetaEntity?

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(meta: AppMetaEntity)

    @Query("UPDATE app_meta SET excludedByUser = :excluded WHERE packageName = :pkg")
    suspend fun setExcluded(pkg: String, excluded: Boolean)
}

@Dao
interface GoalDao {
    @Query("SELECT * FROM goals ORDER BY createdAt")
    fun observeAll(): Flow<List<GoalEntity>>

    @Query("SELECT * FROM goals WHERE enabled = 1")
    suspend fun enabled(): List<GoalEntity>

    @Query("SELECT COUNT(*) FROM goals WHERE enabled = 1")
    suspend fun countEnabled(): Int

    @Query("SELECT * FROM goals WHERE id = :id")
    suspend fun get(id: Long): GoalEntity?

    @Insert
    suspend fun insert(goal: GoalEntity): Long

    @Update
    suspend fun update(goal: GoalEntity)

    @Query("DELETE FROM goals WHERE id = :id")
    suspend fun delete(id: Long)
}

@Dao
interface ReflectionDao {
    @Query("SELECT * FROM reflections WHERE epochDay = :day")
    suspend fun forDay(day: Long): ReflectionEntity?

    @Query("SELECT * FROM reflections WHERE epochDay BETWEEN :fromDay AND :toDay")
    suspend fun range(fromDay: Long, toDay: Long): List<ReflectionEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsert(reflection: ReflectionEntity)
}

@Dao
interface NudgeDao {
    @Query("SELECT level FROM nudge_log WHERE goalId = :goalId AND epochDay = :day")
    suspend fun sentLevels(goalId: Long, day: Long): List<Int>

    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun record(log: NudgeLogEntity)

    @Query("DELETE FROM nudge_log WHERE epochDay < :beforeDay")
    suspend fun pruneBefore(beforeDay: Long)
}
