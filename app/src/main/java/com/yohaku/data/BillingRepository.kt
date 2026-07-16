package com.yohaku.data

import android.app.Activity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** 課金操作の結果。ユーザーキャンセルはエラー扱いしない(design.md §5)。 */
sealed interface PurchaseResult {
    data object Success : PurchaseResult
    data object Cancelled : PurchaseResult
    data object Offline : PurchaseResult
    data class Error(val message: String) : PurchaseResult
}

/**
 * Pro(年額サブスク pro_yearly)の購入状態と操作。
 * - isProはDataStoreキャッシュを起点に、起動時のPlay照会で更新される
 * - 照会失敗時は即降格せず7日間の猶予(design.md §2.2)
 */
interface BillingRepository {
    val isPro: Flow<Boolean>

    /** 起動時などにPlayへ照会してキャッシュを再検証する。オフライン時は何もしない。 */
    suspend fun refresh()

    suspend fun launchPurchase(activity: Activity): PurchaseResult

    suspend fun restore(): PurchaseResult
}

/**
 * 開発・テスト用Fake。isProはSettingsRepositoryのproCachedをそのまま反映し、
 * 購入・復元は常に成功してキャッシュを書き換える。
 * デバッグビルドで実課金なしに枠制御・ペイウォールの全フローを検証できる。
 */
fun fakeBillingRepository(
    settings: SettingsRepository,
    todayEpochDay: suspend () -> Long,
): BillingRepository = object : BillingRepository {

    override val isPro: Flow<Boolean> = settings.settings.map { it.proCached }

    override suspend fun refresh() {
        // Fakeでは何もしない(キャッシュが常に真実)
    }

    override suspend fun launchPurchase(activity: Activity): PurchaseResult {
        settings.setProCached(isPro = true, verifiedAtEpochDay = todayEpochDay())
        return PurchaseResult.Success
    }

    override suspend fun restore(): PurchaseResult {
        settings.setProCached(isPro = true, verifiedAtEpochDay = todayEpochDay())
        return PurchaseResult.Success
    }
}
