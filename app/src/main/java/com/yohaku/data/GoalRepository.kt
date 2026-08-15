package com.yohaku.data

import com.yohaku.data.db.GoalEntity
import com.yohaku.data.db.YohakuDatabase
import com.yohaku.domain.Goal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

interface GoalRepository {
    fun observeGoals(): Flow<List<Goal>>
    suspend fun enabledGoals(): List<Goal>
    /** 新規追加/更新。個数制限は無い(ADR-0001)。返り値は保存されたid。 */
    suspend fun upsert(goal: GoalEntity): Long
    suspend fun delete(id: Long)
}

fun goalRepository(db: YohakuDatabase, now: () -> Long = System::currentTimeMillis): GoalRepository =
    object : GoalRepository {
        private val dao = db.goalDao()

        override fun observeGoals(): Flow<List<Goal>> =
            dao.observeAll().map { list -> list.map(::toDomain) }

        override suspend fun enabledGoals(): List<Goal> = dao.enabled().map(::toDomain)

        override suspend fun upsert(goal: GoalEntity): Long =
            if (goal.id == 0L) {
                dao.insert(goal.copy(createdAt = now()))
            } else {
                dao.update(goal)
                goal.id
            }

        override suspend fun delete(id: Long) = dao.delete(id)
    }

private fun toDomain(e: GoalEntity) =
    Goal(e.id, e.type, e.packageName, e.limitMinutes, e.enabled)
