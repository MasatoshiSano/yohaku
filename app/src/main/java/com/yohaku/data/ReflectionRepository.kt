package com.yohaku.data

import com.yohaku.data.db.ReflectionEntity
import com.yohaku.data.db.YohakuDatabase
import com.yohaku.domain.ReflectionDay

/** 夜の自己申告(鏡)。未回答=NONE。 */
enum class ReflectionMark { NONE, GOOD, MIXED }

/**
 * 自己申告の記録。Roomが唯一の出どころで、DataStoreには持たない。
 * 「きょうの印」も「物語が数える日々」も同じ1テーブルから読む。
 */
interface ReflectionRepository {
    suspend fun markFor(epochDay: Long): ReflectionMark
    suspend fun record(epochDay: Long, mark: ReflectionMark)
    /** [fromDay, toDay] の申告。物語ふりかえり用。 */
    suspend fun range(fromDay: Long, toDay: Long): List<ReflectionDay>
}

fun reflectionRepository(
    db: YohakuDatabase,
    now: () -> Long = System::currentTimeMillis,
): ReflectionRepository = object : ReflectionRepository {

    private val dao = db.reflectionDao()

    override suspend fun markFor(epochDay: Long): ReflectionMark =
        when (dao.forDay(epochDay)?.good) {
            true -> ReflectionMark.GOOD
            false -> ReflectionMark.MIXED
            null -> ReflectionMark.NONE
        }

    override suspend fun record(epochDay: Long, mark: ReflectionMark) {
        if (mark == ReflectionMark.NONE) return
        dao.upsert(
            ReflectionEntity(
                epochDay = epochDay,
                good = mark == ReflectionMark.GOOD,
                recordedAt = now(),
            ),
        )
    }

    override suspend fun range(fromDay: Long, toDay: Long): List<ReflectionDay> =
        dao.range(fromDay, toDay).map { ReflectionDay(it.epochDay, it.good) }
}
