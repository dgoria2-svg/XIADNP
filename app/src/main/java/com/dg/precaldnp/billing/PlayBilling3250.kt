package com.dg.precaldnp.billing

import android.app.Activity
import android.content.Context
import com.dg.precaldnp.R
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClient.BillingResponseCode
import com.android.billingclient.api.BillingClient.ProductType
import com.android.billingclient.api.BillingClientStateListener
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

    /**
     * Intencionalmente deshabilitado hasta que un backend autenticado verifique
     * cada purchaseToken con Google Play y gestione ACK/restauracion/RTDN.
     * No puede iniciarse un cargo sin posibilidad de resolverlo con seguridad.
     */
    @Suppress("UNUSED_PARAMETER")
    fun launchSubscription3250(
        activity3250: Activity,
        offerToken3250: String
    ): BillingResult = BillingResult.newBuilder()
        .setResponseCode(BillingResponseCode.DEVELOPER_ERROR)
        .setDebugMessage("billing_backend_verification_required")
        .build()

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

    /**
     * QueryPurchases / onPurchasesUpdated son evidencias locales, NO autoridad
     * comercial. Incluso PURCHASED puede revocarse y no acredita titularidad.
     * Nunca ACK local, ni entitlement=true, antes de validacion externa segura.
     */
    private fun processPurchases3250(purchases3250: List<Purchase>) {
        listener3250.onEntitlementChanged3250(false)
        if (purchases3250.any {
                it.products.contains(subscriptionProductId3250) &&
                    it.purchaseState == Purchase.PurchaseState.PURCHASED
            }) {
            listener3250.onBillingMessage3250(
                BillingResponseCode.SERVICE_UNAVAILABLE,
                "billing_backend_verification_required"
            )
        }
    }

    override fun close() {
        billingClient3250.endConnection()
    }
}
