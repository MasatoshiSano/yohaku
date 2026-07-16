package com.yohaku.data

import android.app.Activity
import android.content.Context
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** ProサブスクのプロダクトID(Play Console側の設定と一致させること)。 */
const val PRO_PRODUCT_ID = "pro_yearly"

/** 照会失敗時に即降格しない猶予日数(design.md §2.2)。 */
const val PRO_GRACE_DAYS = 7L

/**
 * 実Play Billing実装(design.md §4.2 / FR-6)。
 * - isProはDataStoreキャッシュを起点にし、refresh()のPlay照会で更新
 * - 接続はBillingClientの切断が頻発する前提で毎操作時に確立を試みる(design.md §10-6)
 * - サーバーレスのためローカル検証のみ(acknowledge+purchaseState確認)
 */
fun playBillingRepository(
    context: Context,
    settings: SettingsRepository,
    todayEpochDay: suspend () -> Long,
): BillingRepository = object : BillingRepository, PurchasesUpdatedListener {

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val client: BillingClient = BillingClient.newBuilder(context)
        .setListener(this)
        .enablePendingPurchases(
            PendingPurchasesParams.newBuilder().enableOneTimeProducts().build(),
        )
        .build()

    override val isPro: Flow<Boolean> = settings.settings.map { it.proCached }

    /** 購入フロー完了の待ち合わせ(launchPurchase中のみ非null)。 */
    private var purchaseWaiter: ((PurchaseResult) -> Unit)? = null

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        val outcome = when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val pro = purchases.orEmpty().firstOrNull { PRO_PRODUCT_ID in it.products }
                if (pro != null && pro.purchaseState == Purchase.PurchaseState.PURCHASED) {
                    scope.launch { grantPro(pro) }
                    PurchaseResult.Success
                } else {
                    PurchaseResult.Error("purchase not found in result")
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> PurchaseResult.Cancelled
            BillingClient.BillingResponseCode.NETWORK_ERROR,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
            -> PurchaseResult.Offline
            else -> PurchaseResult.Error("billing error: ${result.responseCode}")
        }
        purchaseWaiter?.invoke(outcome)
        purchaseWaiter = null
    }

    private suspend fun grantPro(purchase: Purchase) {
        if (!purchase.isAcknowledged) {
            client.acknowledgePurchase(
                AcknowledgePurchaseParams.newBuilder()
                    .setPurchaseToken(purchase.purchaseToken)
                    .build(),
            ) { /* 失敗しても次回refreshで再試行される */ }
        }
        settings.setProCached(isPro = true, verifiedAtEpochDay = todayEpochDay())
    }

    /** 接続を確立する。既に接続済みなら即true。 */
    private suspend fun ensureConnected(): Boolean {
        if (client.isReady) return true
        return suspendCancellableCoroutine { cont ->
            client.startConnection(object : BillingClientStateListener {
                override fun onBillingSetupFinished(result: BillingResult) {
                    if (cont.isActive) {
                        cont.resume(result.responseCode == BillingClient.BillingResponseCode.OK)
                    }
                }

                override fun onBillingServiceDisconnected() {
                    if (cont.isActive) cont.resume(false)
                }
            })
        }
    }

    override suspend fun refresh() {
        if (!ensureConnected()) return  // オフライン等: キャッシュ維持(猶予はrefresh成功時に判定)
        val params = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        val (result, purchases) = suspendCancellableCoroutine { cont ->
            client.queryPurchasesAsync(params) { r, p ->
                if (cont.isActive) cont.resume(r to p)
            }
        }
        if (result.responseCode != BillingClient.BillingResponseCode.OK) return

        val pro = purchases.firstOrNull {
            PRO_PRODUCT_ID in it.products && it.purchaseState == Purchase.PurchaseState.PURCHASED
        }
        val current = settings.current()
        val today = todayEpochDay()
        when {
            pro != null -> grantPro(pro)
            // 照会は成功したがProが無い: 猶予期間を過ぎていたら降格(FR-6-5: データは非破壊)
            current.proCached && today - current.proVerifiedAtEpochDay > PRO_GRACE_DAYS ->
                settings.setProCached(isPro = false, verifiedAtEpochDay = today)
        }
    }

    override suspend fun launchPurchase(activity: Activity): PurchaseResult {
        if (!ensureConnected()) return PurchaseResult.Offline

        val productParams = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRO_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build(),
                ),
            )
            .build()
        val details: ProductDetails = suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(productParams) { r, detailsResult ->
                val found = if (r.responseCode == BillingClient.BillingResponseCode.OK) {
                    detailsResult.productDetailsList.firstOrNull()
                } else {
                    null
                }
                if (cont.isActive) cont.resume(found)
            }
        } ?: return PurchaseResult.Error("product not found: $PRO_PRODUCT_ID")

        val offerToken = details.subscriptionOfferDetails?.firstOrNull()?.offerToken
            ?: return PurchaseResult.Error("no subscription offer")

        return suspendCancellableCoroutine { cont ->
            purchaseWaiter = { outcome -> if (cont.isActive) cont.resume(outcome) }
            val flowParams = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(details)
                            .setOfferToken(offerToken)
                            .build(),
                    ),
                )
                .build()
            val launch = client.launchBillingFlow(activity, flowParams)
            if (launch.responseCode != BillingClient.BillingResponseCode.OK) {
                purchaseWaiter = null
                if (cont.isActive) cont.resume(PurchaseResult.Error("launch failed: ${launch.responseCode}"))
            }
        }
    }

    override suspend fun restore(): PurchaseResult {
        if (!ensureConnected()) return PurchaseResult.Offline
        val before = settings.current().proCached
        refresh()
        return if (settings.current().proCached) {
            PurchaseResult.Success
        } else if (before) {
            PurchaseResult.Error("no active subscription")
        } else {
            PurchaseResult.Error("no purchase to restore")
        }
    }
}
