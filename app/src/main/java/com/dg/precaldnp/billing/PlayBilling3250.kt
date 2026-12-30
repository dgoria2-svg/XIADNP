package com.dg.precaldnp.billing

import android.content.Context
import android.util.Log
import android.os.Handler
import android.os.Looper
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryPurchasesParams
import com.dg.precaldnp.monetization.PlansCatalog3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250
import java.util.concurrent.atomic.AtomicInteger
import java.util.concurrent.atomic.AtomicBoolean

object PlayBilling3250 {
    private const val TAG_3250 = "PLAY_BILLING3250"

    fun hasEntitlement3250(
        type3250: PrecalTrialUsage3250.Type3250,
        purchasedProducts3250: Set<String>
    ): Boolean = PlansCatalog3250.COMPLETE_PRODUCT_3250 in purchasedProducts3250

    fun purchasedProductIds3250(purchases3250: List<Purchase>): Set<String> =
        purchases3250
            .filter { it.purchaseState == Purchase.PurchaseState.PURCHASED }
            .flatMap { it.products }
            .toSet()

    fun checkEntitlement3250(
        context3250: Context,
        type3250: PrecalTrialUsage3250.Type3250,
        callback3250: (Boolean?) -> Unit
    ) {
        val completed3250 = AtomicBoolean(false)
        val client3250 = BillingClient.newBuilder(context3250.applicationContext)
            .setListener(PurchasesUpdatedListener { _, _ -> })
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
            )
            .enableAutoServiceReconnection()
            .build()

        val handler3250 = Handler(Looper.getMainLooper())
        lateinit var timeout3250: Runnable
        fun complete3250(entitled3250: Boolean?) {
            if (completed3250.compareAndSet(false, true)) {
                handler3250.removeCallbacks(timeout3250)
                handler3250.post {
                    client3250.endConnection()
                    callback3250(entitled3250)
                }
            }
        }

        timeout3250 = Runnable { complete3250(null) }
        handler3250.postDelayed(timeout3250, 10000L)
        client3250.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result3250: BillingResult) {
                if (result3250.responseCode != BillingClient.BillingResponseCode.OK) {
                    complete3250(null)
                    return
                }
                val params3250 = QueryPurchasesParams.newBuilder()
                    .setProductType(BillingClient.ProductType.SUBS)
                    .build()
                client3250.queryPurchasesAsync(params3250) { queryResult3250, purchases3250 ->
                    if (queryResult3250.responseCode != BillingClient.BillingResponseCode.OK) {
                        complete3250(null)
                        return@queryPurchasesAsync
                    }

                    val entitled3250 =
                        hasEntitlement3250(type3250, purchasedProductIds3250(purchases3250))
                    acknowledgeOwnedPurchases3250(client3250, purchases3250) {
                        complete3250(entitled3250)
                    }
                }
            }

            override fun onBillingServiceDisconnected() {
                complete3250(null)
            }
        })
    }

    fun acknowledgeOwnedPurchases3250(
        billingClient3250: BillingClient,
        purchases3250: List<Purchase>,
        onComplete3250: () -> Unit = {}
    ) {
        val toAcknowledge3250 = purchases3250
            .filter {
                it.purchaseState == Purchase.PurchaseState.PURCHASED &&
                    !it.isAcknowledged &&
                    it.products.any { product3250 ->
                        product3250 == PlansCatalog3250.COMPLETE_PRODUCT_3250
                    }
            }
        if (toAcknowledge3250.isEmpty()) {
            onComplete3250()
            return
        }
        val remaining3250 = AtomicInteger(toAcknowledge3250.size)
        val completed3250 = AtomicBoolean(false)
        toAcknowledge3250.forEach { purchase3250 ->
            val params3250 = AcknowledgePurchaseParams.newBuilder()
                .setPurchaseToken(purchase3250.purchaseToken)
                .build()
            billingClient3250.acknowledgePurchase(params3250) { result3250 ->
                if (result3250.responseCode != BillingClient.BillingResponseCode.OK) {
                    Log.e(
                        TAG_3250,
                        "Purchase acknowledgement failed: ${result3250.responseCode}"
                    )
                }
                if (remaining3250.decrementAndGet() == 0 &&
                    completed3250.compareAndSet(false, true)
                ) {
                    onComplete3250()
                }
            }
        }
    }
}
