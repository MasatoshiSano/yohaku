package com.yohaku.data

import com.yohaku.data.db.GoalEntity
import com.yohaku.data.db.YohakuDatabase
import com.yohaku.domain.Goal
import com.yohaku.domain.canAddGoal
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 枠超過の拒否をUIに伝える(Tsuzuku方式の二層防御)。 */
sealed interface GoalWriteResult {
    data class Saved(val id: Long) : GoalWriteResult
    data object BlockedByFreeTier : GoalWriteResult
}

interface GoalRepository {
    fun observeGoals(): Flow<List<Goal>>
    suspend fun enabledGoals(): List<Goal>
    /** 新規追加/再有効化。isProは呼び出し側から渡す(最終防御)。 */
    suspend fun upsert(goal: GoalEntity, isPro: Boolean): GoalWriteResult
    suspend fun delete(id: Long)
}

fun goalRepository(db: YohakuDatabase, now: () -> Long = System::currentTimeMillis): GoalRepository =
    object : GoalRepository {
        private val dao = db.goalDao()

        override fun observeGoals(): Flow<List<Goal>> =
            dao.observeAll().map { list -> list.map(::toDomain) }

        override suspend fun enabledGoals(): List<Goal> = dao.enabled().map(::toDomain)

        override suspend fun upsert(goal: GoalEntity, isPro: Boolean): GoalWriteResult {
            val isActivating = goal.enabled &&
                (goal.id == 0L || dao.get(goal.id)?.enabled == false)
            if (isActivating && !canAddGoal(dao.countEnabled(), isPro)) {
                return GoalWriteResult.BlockedByFreeTier
            }
            return if (goal.id == 0L) {
                GoalWriteResult.Saved(dao.insert(goal.copy(createdAt = now())))
            } else {
                dao.update(goal)
                GoalWriteResult.Saved(goal.id)
            }
        }

        override suspend fun delete(id: Long) = dao.delete(id)
    }

private fun toDomain(e: GoalEntity) =
    Goal(e.id, e.type, e.packageName, e.limitMinutes, e.enabled)
