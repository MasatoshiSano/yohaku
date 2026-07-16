package com.yohaku.data

import android.content.Context
import android.content.pm.PackageManager
import com.yohaku.data.db.AppMetaEntity
import com.yohaku.data.db.UsageDayEntity
import com.yohaku.data.db.YohakuDatabase
import com.yohaku.domain.startOfDayMillis
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.ZoneId

/** 表示用: パッケージ名+ラベル+当日分。 */
data class UsageRow(val packageName: String, val label: String, val minutes: Int)

interface UsageRepository {
    /** 権限の実効有無。 */
    fun hasPermission(): Boolean

    /** 指定日のアプリ別使用(分)。除外パッケージを反映済み。 */
    suspend fun dayUsageMinutes(epochDay: Long): Map<String, Int>

    /** 当日をライブ集計(メモリのみ、DBに書かない — critic M-4)。 */
    fun liveTodayMinutes(epochDay: Long): Map<String, Int>

    /** 範囲の日別合計(分)。ふりかえり用。 */
    fun observeRangeTotals(fromDay: Long, toDay: Long): Flow<Map<Long, Int>>

    /** app_metaのラベル(なければパッケージ名)。 */
    suspend fun label(packageName: String): String

    suspend fun setExcluded(packageName: String, excluded: Boolean)
    fun observeAppMeta(): Flow<List<AppMetaEntity>>

    /** 当日[0:00, now)を集計しDBを全置換+app_metaラベル更新(Workerのみが呼ぶ)。 */
    suspend fun syncToday(epochDay: Long)

    /** 過去日を確定集計する(confirmed=true・不変)。既にconfirmedなら何もしない。 */
    suspend fun confirmDay(epochDay: Long)
}

fun usageRepository(
    context: Context,
    db: YohakuDatabase,
    collector: UsageCollector,
    zone: ZoneId = ZoneId.systemDefault(),
): UsageRepository = object : UsageRepository {

    private val usageDao = db.usageDao()
    private val appMetaDao = db.appMetaDao()

    override fun hasPermission(): Boolean = collector.hasPermission()

    private suspend fun excludedSet(): Set<String> {
        val auto = defaultExcludedPackages(context)
        val manual = appMetaDao.all().filter { it.excludedByUser }.map { it.packageName }
        return auto + manual
    }

    override suspend fun dayUsageMinutes(epochDay: Long): Map<String, Int> {
        val excluded = excludedSet()
        return usageDao.forDay(epochDay)
            .filterNot { it.packageName in excluded }
            .associate { it.packageName to (it.foregroundMs / 60000L).toInt() }
    }

    override fun liveTodayMinutes(epochDay: Long): Map<String, Int> {
        val from = startOfDayMillis(epochDay, zone)
        val now = System.currentTimeMillis()
        val auto = defaultExcludedPackages(context)
        return collector.collect(from, now, isFinalized = false)
            .filterNot { it.key in auto }
            .mapValues { (_, ms) -> (ms / 60000L).toInt() }
    }

    override fun observeRangeTotals(fromDay: Long, toDay: Long): Flow<Map<Long, Int>> =
        usageDao.observeRange(fromDay, toDay).map { rows ->
            val excluded = defaultExcludedPackages(context)
            rows.filterNot { it.packageName in excluded }
                .groupBy { it.epochDay }
                .mapValues { (_, dayRows) -> (dayRows.sumOf { it.foregroundMs } / 60000L).toInt() }
        }

    override suspend fun label(packageName: String): String {
        appMetaDao.get(packageName)?.let { return it.label }
        return runCatching {
            val pm = context.packageManager
            pm.getApplicationLabel(pm.getApplicationInfo(packageName, 0)).toString()
        }.getOrDefault(packageName)
    }

    override suspend fun setExcluded(packageName: String, excluded: Boolean) {
        appMetaDao.get(packageName)?.let { appMetaDao.setExcluded(packageName, excluded) }
    }

    override fun observeAppMeta(): Flow<List<AppMetaEntity>> = appMetaDao.observeAll()

    override suspend fun syncToday(epochDay: Long) {
        val from = startOfDayMillis(epochDay, zone)
        val now = System.currentTimeMillis()
        val usage = collector.collect(from, now, isFinalized = false)
        writeDay(epochDay, usage, now, confirmed = false)
    }

    override suspend fun confirmDay(epochDay: Long) {
        val existing = usageDao.forDay(epochDay)
        if (existing.isNotEmpty() && existing.all { it.confirmed }) return
        val from = startOfDayMillis(epochDay, zone)
        val to = startOfDayMillis(epochDay + 1, zone)
        val usage = collector.collect(from, to, isFinalized = true)
        writeDay(epochDay, usage, System.currentTimeMillis(), confirmed = true)
    }

    private suspend fun writeDay(epochDay: Long, usage: Map<String, Long>, at: Long, confirmed: Boolean) {
        val rows = usage.map { (pkg, ms) -> UsageDayEntity(pkg, epochDay, ms, at, confirmed) }
        usageDao.replaceDay(epochDay, rows)
        updateLabels(usage.keys, at)
    }

    private suspend fun updateLabels(packages: Set<String>, at: Long) {
        val pm = context.packageManager
        for (pkg in packages) {
            val label = runCatching {
                pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0)).toString()
            }.getOrNull()
            val existing = appMetaDao.get(pkg)
            appMetaDao.upsert(
                AppMetaEntity(
                    packageName = pkg,
                    label = label ?: existing?.label ?: pkg,  // 取得失敗はキャッシュ→パッケージ名(critic C-1縮退)
                    excludedByUser = existing?.excludedByUser ?: false,
                    lastSeenAt = at,
                ),
            )
        }
    }
}
