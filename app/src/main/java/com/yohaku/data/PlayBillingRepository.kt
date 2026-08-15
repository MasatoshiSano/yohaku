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
import java.util.concurrent.atomic.AtomicReference
import kotlin.coroutines.resume
import kotlinx.coroutines.suspendCancellableCoroutine

/** Proのプロダクトid(Play Console側の設定と一致させること)。買い切り=INAPP・非消費型。 */
const val PRO_PRODUCT_ID = "pro_lifetime"

/** 照会でProが見つからなくても即降格しない猶予日数(返金反映の遅延・一時障害への保険)。 */
const val PRO_GRACE_DAYS = 7L

/**
 * 実Play Billing実装(ADR-0001)。
 * - 商品は買い切り(INAPP・非消費型)。サブスクの期限管理は持たない
 * - isProはDataStoreキャッシュを起点にし、refresh()のPlay照会で更新
 * - 接続はBillingClientの切断が頻発する前提で毎操作時に確立を試みる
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

    /**
     * 購入フロー完了の待ち合わせ(launchPurchase中のみ非null)。
     * Playのコールバックスレッドとコルーチンの双方から触るためAtomicReferenceで保持する。
     */
    private val purchaseWaiter = AtomicReference<((PurchaseResult) -> Unit)?>(null)

    /** 一度取得したProductDetailsのキャッシュ(価格表示と購入で使い回す)。 */
    private val cachedDetails = AtomicReference<ProductDetails?>(null)

    override fun onPurchasesUpdated(result: BillingResult, purchases: List<Purchase>?) {
        val outcome = when (result.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val pro = purchases.orEmpty().firstOrNull { PRO_PRODUCT_ID in it.products }
                when {
                    pro == null -> PurchaseResult.Error("purchase not found in result")
                    pro.purchaseState == Purchase.PurchaseState.PURCHASED -> {
                        scope.launch { grantPro(pro) }
                        PurchaseResult.Success
                    }
                    // コンビニ払い等: 承認待ち。まだProにはしない
                    pro.purchaseState == Purchase.PurchaseState.PENDING -> PurchaseResult.Pending
                    else -> PurchaseResult.Error("unexpected purchase state: ${pro.purchaseState}")
                }
            }
            BillingClient.BillingResponseCode.USER_CANCELED -> PurchaseResult.Cancelled
            BillingClient.BillingResponseCode.NETWORK_ERROR,
            BillingClient.BillingResponseCode.SERVICE_UNAVAILABLE,
            -> PurchaseResult.Offline
            BillingClient.BillingResponseCode.ITEM_ALREADY_OWNED -> {
                scope.launch { refresh() }
                PurchaseResult.Success
            }
            else -> PurchaseResult.Error("billing error: ${result.responseCode}")
        }
        purchaseWaiter.getAndSet(null)?.invoke(outcome)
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
            .setProductType(BillingClient.ProductType.INAPP)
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
            // 照会は成功したがProが無い: 猶予を過ぎていたら降格(データは非破壊)
            current.proCached && today - current.proVerifiedAtEpochDay > PRO_GRACE_DAYS ->
                settings.setProCached(isPro = false, verifiedAtEpochDay = today)
        }
    }

    /** ProductDetailsを取得(キャッシュ優先)。 */
    private suspend fun productDetails(): ProductDetails? {
        cachedDetails.get()?.let { return it }
        if (!ensureConnected()) return null
        val productParams = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(PRO_PRODUCT_ID)
                        .setProductType(BillingClient.ProductType.INAPP)
                        .build(),
                ),
            )
            .build()
        val found: ProductDetails? = suspendCancellableCoroutine { cont ->
            client.queryProductDetailsAsync(productParams) { r, detailsResult ->
                val d = if (r.responseCode == BillingClient.BillingResponseCode.OK) {
                    detailsResult.productDetailsList.firstOrNull()
                } else {
                    null
                }
                if (cont.isActive) cont.resume(d)
            }
        }
        if (found != null) cachedDetails.set(found)
        return found
    }

    override suspend fun priceLabel(): String? =
        productDetails()?.oneTimePurchaseOfferDetails?.formattedPrice

    override suspend fun launchPurchase(activity: Activity): PurchaseResult {
        if (!ensureConnected()) return PurchaseResult.Offline
        val details = productDetails()
            ?: return PurchaseResult.Error("product not found: $PRO_PRODUCT_ID")

        return suspendCancellableCoroutine { cont ->
            // 購入フローが二重に走らないよう、先客が居れば譲らない
            if (!purchaseWaiter.compareAndSet(null, { outcome -> if (cont.isActive) cont.resume(outcome) })) {
                cont.resume(PurchaseResult.Error("purchase already in progress"))
                return@suspendCancellableCoroutine
            }
            // 画面破棄などでキャンセルされたら待ち合わせを解除する(リーク防止)
            cont.invokeOnCancellation { purchaseWaiter.set(null) }

            val flowParams = BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        // 買い切り(INAPP)はofferTokenを持たない
                        BillingFlowParams.ProductDetailsParams.newBuilder()
                            .setProductDetails(details)
                            .build(),
                    ),
                )
                .build()
            val launch = client.launchBillingFlow(activity, flowParams)
            if (launch.responseCode != BillingClient.BillingResponseCode.OK) {
                purchaseWaiter.set(null)
                if (cont.isActive) cont.resume(PurchaseResult.Error("launch failed: ${launch.responseCode}"))
            }
        }
    }

    override suspend fun restore(): PurchaseResult {
        if (!ensureConnected()) return PurchaseResult.Offline
        refresh()
        return if (settings.current().proCached) {
            PurchaseResult.Success
        } else {
            PurchaseResult.NothingToRestore
        }
    }
}
