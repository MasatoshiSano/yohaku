package com.yohaku.fake

import android.app.Activity
import com.yohaku.data.AppSettings
import com.yohaku.data.BillingRepository
import com.yohaku.data.GoalRepository
import com.yohaku.data.PurchaseResult
import com.yohaku.data.ReflectionMark
import com.yohaku.data.ReflectionRepository
import com.yohaku.data.SettingsRepository
import com.yohaku.data.ThemeMode
import com.yohaku.data.UsageRepository
import com.yohaku.data.db.AppMetaEntity
import com.yohaku.data.db.GoalEntity
import com.yohaku.domain.Goal
import com.yohaku.domain.ReflectionDay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.map

/**
 * ViewModelテスト用のインメモリ実装。
 *
 * 本番のRepositoryはすべてinterface + ファクトリ関数なので、
 * Androidフレームワークに触れずにViewModelの振る舞いだけを検証できる。
 */

class FakeUsageRepository(
    var permission: Boolean = true,
    /** epochDay -> パッケージ別分数。当日ライブ集計もここから引く。 */
    val byDay: MutableMap<Long, Map<String, Int>> = mutableMapOf(),
    val labels: MutableMap<String, String> = mutableMapOf(),
) : UsageRepository {

    /** liveTodayMinutes が呼ばれるたびに返す値を差し替えたいとき用。 */
    var liveOverride: (() -> Map<String, Int>)? = null

    private val appMeta = MutableStateFlow<List<AppMetaEntity>>(emptyList())
    val rangeTotals = MutableStateFlow<Map<Long, Int>>(emptyMap())
    var earliest: Long? = null

    var syncedDays = mutableListOf<Long>()
    var confirmedDays = mutableListOf<Long>()

    override suspend fun hasPermission(): Boolean = permission

    override suspend fun dayUsageMinutes(epochDay: Long): Map<String, Int> =
        byDay[epochDay].orEmpty()

    override suspend fun liveTodayMinutes(epochDay: Long): Map<String, Int> =
        liveOverride?.invoke() ?: byDay[epochDay].orEmpty()

    override fun observeRangeTotals(fromDay: Long, toDay: Long): Flow<Map<Long, Int>> =
        rangeTotals.map { all -> all.filterKeys { it in fromDay..toDay } }

    override suspend fun earliestRecordedDay(): Long? = earliest

    override suspend fun label(packageName: String): String = labels[packageName] ?: packageName

    override suspend fun setExcluded(packageName: String, excluded: Boolean) = Unit

    override fun observeAppMeta(): Flow<List<AppMetaEntity>> = appMeta

    override suspend fun syncToday(epochDay: Long) {
        syncedDays += epochDay
    }

    override suspend fun confirmDay(epochDay: Long) {
        confirmedDays += epochDay
    }
}

class FakeGoalRepository(
    private val goals: MutableList<Goal> = mutableListOf(),
) : GoalRepository {
    private val flow = MutableStateFlow<List<Goal>>(goals.toList())
    private var nextId = 1L

    override fun observeGoals(): Flow<List<Goal>> = flow

    override suspend fun enabledGoals(): List<Goal> = goals.filter { it.enabled }

    override suspend fun upsert(goal: GoalEntity): Long {
        val id = if (goal.id == 0L) nextId++ else goal.id
        goals.removeAll { it.id == id }
        goals += Goal(id, goal.type, goal.packageName, goal.limitMinutes, goal.enabled)
        flow.value = goals.toList()
        return id
    }

    override suspend fun delete(id: Long) {
        goals.removeAll { it.id == id }
        flow.value = goals.toList()
    }
}

class FakeReflectionRepository : ReflectionRepository {
    val marks = mutableMapOf<Long, ReflectionMark>()

    override suspend fun markFor(epochDay: Long): ReflectionMark =
        marks[epochDay] ?: ReflectionMark.NONE

    override suspend fun record(epochDay: Long, mark: ReflectionMark) {
        if (mark != ReflectionMark.NONE) marks[epochDay] = mark
    }

    override suspend fun range(fromDay: Long, toDay: Long): List<ReflectionDay> =
        marks.filterKeys { it in fromDay..toDay }
            .map { (day, mark) -> ReflectionDay(day, mark == ReflectionMark.GOOD) }
}

class FakeSettingsRepository(initial: AppSettings = AppSettings()) : SettingsRepository {
    private val state = MutableStateFlow(initial)

    override val settings: Flow<AppSettings> = state
    override suspend fun current(): AppSettings = state.value

    override suspend fun setThemeMode(mode: ThemeMode) {
        state.value = state.value.copy(themeMode = mode)
    }

    override suspend fun setDynamicColor(enabled: Boolean) {
        state.value = state.value.copy(dynamicColor = enabled)
    }

    override suspend fun setQuietHours(startMinutes: Int, endMinutes: Int) {
        state.value = state.value.copy(quietStartMinutes = startMinutes, quietEndMinutes = endMinutes)
    }

    override suspend fun setWeeklySummaryEnabled(enabled: Boolean) {
        state.value = state.value.copy(weeklySummaryEnabled = enabled)
    }

    override suspend fun setLastSummaryWeekStart(epochDay: Long) {
        state.value = state.value.copy(lastSummaryWeekStartEpochDay = epochDay)
    }

    override suspend fun setLastConfirmedEpochDay(epochDay: Long) {
        state.value = state.value.copy(lastConfirmedEpochDay = epochDay)
    }

    override suspend fun setProCached(isPro: Boolean, verifiedAtEpochDay: Long) {
        state.value = state.value.copy(proCached = isPro, proVerifiedAtEpochDay = verifiedAtEpochDay)
    }

    override suspend fun setIntention(text: String, epochDay: Long) {
        val trimmed = text.trim()
        val previous = state.value.intentionText
        state.value = state.value.copy(
            intentionText = trimmed,
            intentionSettled = true,
            intentionSetAtEpochDay =
            if (previous != trimmed || state.value.intentionSetAtEpochDay == 0L) {
                epochDay
            } else {
                state.value.intentionSetAtEpochDay
            },
        )
    }

    override suspend fun skipIntention() {
        state.value = state.value.copy(intentionSettled = true)
    }

    override suspend fun setNotificationsAsked() {
        state.value = state.value.copy(notificationsAsked = true)
    }
}

class FakeBillingRepository(pro: Boolean = false) : BillingRepository {
    private val state = MutableStateFlow(pro)
    var price: String? = "¥1,800"
    var purchaseResult: PurchaseResult = PurchaseResult.Success

    override val isPro: Flow<Boolean> = state
    override suspend fun refresh() = Unit
    override suspend fun priceLabel(): String? = price

    override suspend fun launchPurchase(activity: Activity): PurchaseResult {
        if (purchaseResult is PurchaseResult.Success) state.value = true
        return purchaseResult
    }

    override suspend fun restore(): PurchaseResult =
        if (state.value) PurchaseResult.Success else PurchaseResult.NothingToRestore

    fun setPro(value: Boolean) {
        state.value = value
    }
}
