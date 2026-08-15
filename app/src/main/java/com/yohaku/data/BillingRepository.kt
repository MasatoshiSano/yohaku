package com.yohaku.data

import android.app.Activity
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * 課金操作の結果。ユーザーキャンセルはエラー扱いしない(design.md §5)。
 * [Error.message] は開発者向けの詳細で、UIにそのまま出さないこと(未ローカライズ)。
 */
sealed interface PurchaseResult {
    data object Success : PurchaseResult
    data object Cancelled : PurchaseResult
    data object Offline : PurchaseResult

    /** コンビニ払い等で承認待ち。まだProではない。 */
    data object Pending : PurchaseResult

    /** 復元を試みたが購入が見つからなかった(エラーではない)。 */
    data object NothingToRestore : PurchaseResult

    data class Error(val message: String) : PurchaseResult
}

/**
 * Pro(買い切り pro_lifetime)の購入状態と操作。ADR-0001。
 * - isProはDataStoreキャッシュを起点に、起動時のPlay照会で更新される
 * - 照会失敗時は即降格せず猶予を置く(オフラインでProを失わせない)
 */
interface BillingRepository {
    val isPro: Flow<Boolean>

    /** 起動時などにPlayへ照会してキャッシュを再検証する。オフライン時は何もしない。 */
    suspend fun refresh()

    /**
     * 購入前に必ず表示する価格文字列(Playのロケール別表示価格)。
     * 取得できなければnull — 呼び出し側は購入導線を出してはならない(Playポリシー)。
     */
    suspend fun priceLabel(): String?

    suspend fun launchPurchase(activity: Activity): PurchaseResult

    suspend fun restore(): PurchaseResult
}

/**
 * 開発・テスト用Fake。isProはSettingsRepositoryのproCachedをそのまま反映し、
 * 購入・復元は常に成功してキャッシュを書き換える。
 * デバッグビルドで実課金なしにペイウォールの全フローを検証できる。
 */
fun fakeBillingRepository(
    settings: SettingsRepository,
    todayEpochDay: suspend () -> Long,
): BillingRepository = object : BillingRepository {

    override val isPro: Flow<Boolean> = settings.settings.map { it.proCached }

    override suspend fun refresh() {
        // Fakeでは何もしない(キャッシュが常に真実)
    }

    override suspend fun priceLabel(): String = "¥1,800"

    override suspend fun launchPurchase(activity: Activity): PurchaseResult {
        settings.setProCached(isPro = true, verifiedAtEpochDay = todayEpochDay())
        return PurchaseResult.Success
    }

    override suspend fun restore(): PurchaseResult {
        settings.setProCached(isPro = true, verifiedAtEpochDay = todayEpochDay())
        return PurchaseResult.Success
    }
}
