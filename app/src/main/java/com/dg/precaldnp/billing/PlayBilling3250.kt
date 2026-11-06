package com.dg.precaldnp.billing

import android.app.Activity
import android.content.Context
import android.util.Log
import com.dg.precaldnp.R
import com.android.billingclient.api.AcknowledgePurchaseParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.PurchasesUpdatedListener
import com.android.billingclient.api.QueryProductDetailsParams
import com.android.billingclient.api.QueryPurchasesParams
import java.io.Closeable

class PlayBilling3250(
    context3250: Context,
    private val subscriptionProductId3250: String,
    private val listener3250: Listener3250
) : PurchasesUpdatedListener, Closeable {

    data class Offer3250(
        val basePlanId3250: String,
        val offerId3250: String?,
        val offerToken3250: String,
        val formattedPrice3250: String,
        val billingPeriod3250: String
    )

    interface Listener3250 {
        fun onBillingReady3250(offers3250: List<Offer3250>)
        fun onEntitlementChanged3250(active3250: Boolean)
        fun onBillingMessage3250(code3250: Int, message3250: String)
    }

    private val appContext3250 =
        context3250.applicationContext

    private var productDetails3250: ProductDetails? = null

    private val billingClient3250 =
        BillingClient.newBuilder(
            appContext3250
        )
            .setListener(
                this
            )
            .enablePendingPurchases(
                PendingPurchasesParams
                    .newBuilder()
                    .enableOneTimeProducts()
                    .build()
            )
            .enableAutoServiceReconnection()
            .build()

    fun connect3250() {
        if (billingClient3250.isReady) {
            queryProductAndPurchases3250()
            return
        }

        billingClient3250.startConnection(
            object : BillingClientStateListener {
                override fun onBillingSetupFinished(
                    billingResult3250: BillingResult
                ) {
                    if (
                        billingResult3250.responseCode ==
                        BillingResponseCode.OK
                    ) {
                        queryProductAndPurchases3250()
                    } else {
                        listener3250.onBillingMessage3250(
                            billingResult3250.responseCode,
                            appContext3250.getString(R.string.billing_error_generic)
                        )
                    }
                }

                override fun onBillingServiceDisconnected() {
                    listener3250.onBillingMessage3250(
                        BillingResponseCode.SERVICE_DISCONNECTED,
                        appContext3250.getString(R.string.billing_disconnected)
                    )
                }
            }
        )
    }

    private fun queryProductAndPurchases3250() {
        queryProduct3250()
        restorePurchases3250()
    }

    fun queryProduct3250() {
        val product3250 =
            QueryProductDetailsParams.Product
                .newBuilder()
                .setProductId(
                    subscriptionProductId3250
                )
                .setProductType(
                    ProductType.SUBS
                )
                .build()

        val params3250 =
            QueryProductDetailsParams
                .newBuilder()
                .setProductList(
                    listOf(
                        product3250
                    )
                )
                .build()

        billingClient3250.queryProductDetailsAsync(
            params3250
        ) {
                billingResult3250,
                productDetailsResult3250 ->

            if (
                billingResult3250.responseCode !=
                BillingResponseCode.OK
            ) {
                listener3250.onBillingMessage3250(
                    billingResult3250.responseCode,
                    appContext3250.getString(R.string.billing_error_generic)
                )
                return@queryProductDetailsAsync
            }

            val details3250 =
                productDetailsResult3250
                    .productDetailsList
                    .firstOrNull {
                        it.productId ==
                            subscriptionProductId3250
                    }

            productDetails3250 =
                details3250

            if (details3250 == null) {
                listener3250.onBillingMessage3250(
                    BillingResponseCode.ITEM_UNAVAILABLE,
                    appContext3250.getString(R.string.billing_subscription_unavailable_fmt,subscriptionProductId3250)
                )
                listener3250.onBillingReady3250(
                    emptyList()
                )
                return@queryProductDetailsAsync
            }

            val offers3250 =
                details3250
                    .subscriptionOfferDetails
                    .orEmpty()
                    .mapNotNull {
                        offerDetails3250 ->

                        val phase3250 =
                            offerDetails3250
                                .pricingPhases
                                .pricingPhaseList
                                .lastOrNull()
                                ?: return@mapNotNull null

                        Offer3250(
                            basePlanId3250 =
                                offerDetails3250.basePlanId,

                            offerId3250 =
                                offerDetails3250.offerId,

                            offerToken3250 =
                                offerDetails3250.offerToken,

                            formattedPrice3250 =
                                phase3250.formattedPrice,

                            billingPeriod3250 =
                                phase3250.billingPeriod
                        )
                    }

            listener3250.onBillingReady3250(
                offers3250
            )
        }
    }

    fun launchSubscription3250(
        activity3250: Activity,
        offerToken3250: String
    ): BillingResult {
        val details3250 =
            productDetails3250
                ?: return BillingResult
                    .newBuilder()
                    .setResponseCode(
                        BillingResponseCode.ITEM_UNAVAILABLE
                    )
                    .setDebugMessage(
                        appContext3250.getString(R.string.billing_product_pending)
                    )
                    .build()

        val offerExists3250 =
            details3250
                .subscriptionOfferDetails
                .orEmpty()
                .any {
                    it.offerToken ==
                        offerToken3250
                }

        if (!offerExists3250) {
            return BillingResult
                .newBuilder()
                .setResponseCode(
                    BillingResponseCode.DEVELOPER_ERROR
                )
                .setDebugMessage(
                    appContext3250.getString(R.string.billing_offer_invalid)
                )
                .build()
        }

        val productParams3250 =
            BillingFlowParams
                .ProductDetailsParams
                .newBuilder()
                .setProductDetails(
                    details3250
                )
                .setOfferToken(
                    offerToken3250
                )
                .build()

        val flowParams3250 =
            BillingFlowParams
                .newBuilder()
                .setProductDetailsParamsList(
                    listOf(
                        productParams3250
                    )
                )
                .build()

        return billingClient3250.launchBillingFlow(
            activity3250,
            flowParams3250
        )
    }

    fun restorePurchases3250() {
        val params3250 =
            QueryPurchasesParams
                .newBuilder()
                .setProductType(
                    ProductType.SUBS
                )
                .build()

        billingClient3250.queryPurchasesAsync(
            params3250
        ) {
                billingResult3250,
                purchases3250 ->

            if (
                billingResult3250.responseCode !=
                BillingResponseCode.OK
            ) {
                listener3250.onBillingMessage3250(
                    billingResult3250.responseCode,
                    appContext3250.getString(R.string.billing_error_generic)
                )
                return@queryPurchasesAsync
            }

            processPurchases3250(
                purchases3250
            )
        }
    }

    override fun onPurchasesUpdated(
        billingResult3250: BillingResult,
        purchases3250: MutableList<Purchase>?
    ) {
        when (
            billingResult3250.responseCode
        ) {
            BillingResponseCode.OK -> {
                processPurchases3250(
                    purchases3250.orEmpty()
                )
            }

            BillingResponseCode.USER_CANCELED -> {
                listener3250.onBillingMessage3250(
                    BillingResponseCode.USER_CANCELED,
                    appContext3250.getString(R.string.billing_purchase_canceled)
                )
            }

            else -> {
                listener3250.onBillingMessage3250(
                    billingResult3250.responseCode,
                    appContext3250.getString(R.string.billing_error_generic)
                )
            }
        }
    }

    private fun processPurchases3250(
        purchases3250: List<Purchase>
    ) {
        var entitled3250 =
            false

        for (
            purchase3250 in
            purchases3250
        ) {
            val isOurProduct3250 =
                purchase3250.products.contains(
                    subscriptionProductId3250
                )

            if (!isOurProduct3250) {
                continue
            }

            if (
                purchase3250.purchaseState ==
                Purchase.PurchaseState.PURCHASED
            ) {
                entitled3250 =
                    true

                if (
                    !purchase3250.isAcknowledged
                ) {
                    acknowledge3250(
                        purchase3250
                    )
                }
            }
        }

        listener3250.onEntitlementChanged3250(
            entitled3250
        )
    }

    private fun acknowledge3250(
        purchase3250: Purchase
    ) {
        val params3250 =
            AcknowledgePurchaseParams
                .newBuilder()
                .setPurchaseToken(
                    purchase3250.purchaseToken
                )
                .build()

        billingClient3250.acknowledgePurchase(
            params3250
        ) {
                result3250 ->

            if (
                result3250.responseCode !=
                BillingResponseCode.OK
            ) {
                listener3250.onBillingMessage3250(
                    result3250.responseCode,
                    appContext3250.getString(R.string.billing_error_generic)
                )
            }
        }
    }

    override fun close() {
        billingClient3250.endConnection()
    }
}
