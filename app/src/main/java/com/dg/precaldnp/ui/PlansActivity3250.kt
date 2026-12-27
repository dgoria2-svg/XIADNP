package com.dg.precaldnp.ui

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.android.billingclient.api.BillingFlowParams
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.QueryProductDetailsParams
import com.dg.precaldnp.billing.PlayBilling3250
import com.dg.precaldnp.R
import com.dg.precaldnp.analytics.PrecalAnalytics3250
import com.dg.precaldnp.monetization.PlansCatalog3250
import com.dg.precaldnp.monetization.FirebaseUsage3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250
import com.google.firebase.auth.FirebaseAuth

/**
 * Consulta de planes y checkout de suscripciones de Google Play.
 */
class PlansActivity3250 : ComponentActivity() {
    companion object {
        const val EXTRA_REQUIRED_TYPE_3250 = "extra_required_measurement_type_3250"
    }

    private val buttons3250 = mutableMapOf<Pair<String, String>, Button>()
    private val offers3250 =
        mutableMapOf<Pair<String, String>, ProductDetails.SubscriptionOfferDetails>()
    private val productDetails3250 = mutableMapOf<String, ProductDetails>()
    private var requiredType3250: PrecalTrialUsage3250.Type3250? = null
    private lateinit var billingClient3250: BillingClient
    private lateinit var trial3250: TextView
    private lateinit var status3250: TextView
    private var openedAtMs3250: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_plans_3250)
        requiredType3250 = intent.getStringExtra(EXTRA_REQUIRED_TYPE_3250)
            ?.let { runCatching { PrecalTrialUsage3250.Type3250.valueOf(it) }.getOrNull() }
        openedAtMs3250 = SystemClock.elapsedRealtime()
        PrecalAnalytics3250.track3250(this, "planes_vistos", "planes", "abierto")
        UiInsets3250.applySystemBarsPadding3250(findViewById(R.id.rootPlans3250))
        trial3250 = findViewById(R.id.tvTrial3250)
        status3250 = findViewById(R.id.tvPlayStatus3250)

        buttons3250[PlansCatalog3250.PRECAL_PRODUCT_3250 to PlansCatalog3250.MONTHLY_BASE_3250] =
            findViewById(R.id.btnPrecalMonthly3250)
        buttons3250[PlansCatalog3250.PRECAL_PRODUCT_3250 to PlansCatalog3250.ANNUAL_BASE_3250] =
            findViewById(R.id.btnPrecalAnnual3250)
        buttons3250[PlansCatalog3250.COMPLETE_PRODUCT_3250 to PlansCatalog3250.MONTHLY_BASE_3250] =
            findViewById(R.id.btnCompleteMonthly3250)
        buttons3250[PlansCatalog3250.COMPLETE_PRODUCT_3250 to PlansCatalog3250.ANNUAL_BASE_3250] =
            findViewById(R.id.btnCompleteAnnual3250)

        // Never display USD reference amounts as if Google Play confirmed them.
        // A valid response provides prices in the buyer's Play currency.
        buttons3250.values.forEach { button3250 ->
            button3250.isEnabled = false
            button3250.setText(R.string.plans_play_loading)
        }
        status3250.setText(R.string.plans_play_loading)

        buttons3250.forEach { (selected3250, button3250) ->
            button3250.setOnClickListener {
                PrecalAnalytics3250.event3250(
                    this, "plan_seleccionado", "plan",
                    selected3250.first + "_" + selected3250.second
                )
                launchPurchase3250(selected3250)
            }
        }
        findViewById<Button>(R.id.btnPlansClose3250).setOnClickListener { finish() }
        PrecalAnalytics3250.event3250(this, "planes_abiertos")
        showTrial3250()
        connectToPlay3250()
    }

    override fun onResume() {
        super.onResume()
        if (::trial3250.isInitialized) showTrial3250()
    }

    private fun showTrial3250() {
        val precal3250 = PrecalTrialUsage3250.snapshot3250(
            this, PrecalTrialUsage3250.Type3250.PRECAL
        )
        val dnp3250 = PrecalTrialUsage3250.snapshot3250(
            this, PrecalTrialUsage3250.Type3250.DNP
        )
        trial3250.text = getString(
            R.string.plans_trial_remaining_fmt, precal3250.remaining3250, dnp3250.remaining3250
        )
        if (FirebaseAuth.getInstance().currentUser == null) return

        FirebaseUsage3250.readCount3250(
            PrecalTrialUsage3250.Type3250.PRECAL, precal3250.used3250
        ) { precalResult3250 ->
            FirebaseUsage3250.readCount3250(
                PrecalTrialUsage3250.Type3250.DNP, dnp3250.used3250
            ) { dnpResult3250 ->
                if (!isFinishing && !isDestroyed) {
                    val remotePrecal3250 = precalResult3250.getOrNull()
                    val remoteDnp3250 = dnpResult3250.getOrNull()
                    if (remotePrecal3250 != null && remoteDnp3250 != null) {
                        trial3250.text = getString(
                            R.string.plans_trial_remaining_fmt,
                            (PrecalTrialUsage3250.FREE_LIMIT_3250 - remotePrecal3250)
                                .coerceAtLeast(0),
                            (PrecalTrialUsage3250.FREE_LIMIT_3250 - remoteDnp3250)
                                .coerceAtLeast(0)
                        )
                    } else {
                        trial3250.setText(R.string.plans_usage_unavailable)
                    }
                }
            }
        }
    }

    private fun connectToPlay3250() {
        PrecalAnalytics3250.track3250(this, "planes_consulta_iniciada", "planes", "iniciado", "producto")
        billingClient3250 = BillingClient.newBuilder(this)
            .setListener { result3250, purchases3250 ->
                onPurchasesUpdated3250(result3250, purchases3250.orEmpty())
            }
            .enablePendingPurchases(
                PendingPurchasesParams.newBuilder().enableOneTimeProducts().build()
            )
            .enableAutoServiceReconnection()
            .build()

        billingClient3250.startConnection(object : BillingClientStateListener {
            override fun onBillingSetupFinished(result3250: BillingResult) {
                if (result3250.responseCode == BillingClient.BillingResponseCode.OK) {
                    queryPlans3250()
                    queryLocalSubscriptions3250()
                } else {
                    showPlayFailure3250(result3250.responseCode)
                }
            }

            override fun onBillingServiceDisconnected() {
                showPlayFailure3250(BillingClient.BillingResponseCode.SERVICE_DISCONNECTED)
            }
        })
    }

    private fun queryLocalSubscriptions3250() {
        val params3250 = QueryPurchasesParams.newBuilder()
            .setProductType(BillingClient.ProductType.SUBS)
            .build()
        billingClient3250.queryPurchasesAsync(params3250) { result3250, purchases3250 ->
            if (result3250.responseCode != BillingClient.BillingResponseCode.OK) {
                PrecalAnalytics3250.track3250(this, "billing_restauracion_error", "billing", "fallo", "servicio_play")
                return@queryPurchasesAsync
            }
            val eligible3250 = setOf(
                PlansCatalog3250.PRECAL_PRODUCT_3250,
                PlansCatalog3250.COMPLETE_PRODUCT_3250
            )
            val productIds3250 = PlayBilling3250.purchasedProductIds3250(purchases3250)
            if (requiredType3250?.let {
                    PlayBilling3250.hasEntitlement3250(it, productIds3250)
                } == true) {
                PlayBilling3250.acknowledgeOwnedPurchases3250(
                    billingClient3250, purchases3250
                ) {
                    runOnUiThread {
                        if (isFinishing || isDestroyed) return@runOnUiThread
                        setResult(RESULT_OK)
                        finish()
                    }
                }
                return@queryPurchasesAsync
            }
            PlayBilling3250.acknowledgeOwnedPurchases3250(billingClient3250, purchases3250)
            var localCount3250 = 0
            for (purchase3250 in purchases3250) {
                val state3250 = when (purchase3250.purchaseState) {
                    Purchase.PurchaseState.PURCHASED -> "comprado_sin_verificar"
                    Purchase.PurchaseState.PENDING -> "pendiente_sin_verificar"
                    else -> null
                } ?: continue
                for (productId3250 in purchase3250.products) {
                    if (productId3250 !in eligible3250) continue
                    localCount3250++
                    PrecalAnalytics3250.localSubscriptionState3250(this, productId3250, state3250)
                }
            }
            PrecalAnalytics3250.event3250(
                this, "billing_restauracion_consultada", "productos_locales", localCount3250.toString()
            )
        }
    }

    private fun queryPlans3250() {
        val params3250 = QueryProductDetailsParams.newBuilder()
            .setProductList(
                listOf(
                    PlansCatalog3250.PRECAL_PRODUCT_3250,
                    PlansCatalog3250.COMPLETE_PRODUCT_3250
                ).map { productId3250 ->
                    QueryProductDetailsParams.Product.newBuilder()
                        .setProductId(productId3250)
                        .setProductType(BillingClient.ProductType.SUBS)
                        .build()
                }
            ).build()

        billingClient3250.queryProductDetailsAsync(params3250) { result3250, productResult3250 ->
            if (result3250.responseCode != BillingClient.BillingResponseCode.OK) {
                showPlayFailure3250(result3250.responseCode)
                return@queryProductDetailsAsync
            }

            // Store the genuine recurring paid price returned by Play. Prefer
            // the bare base plan; if Play only returns an eligible promotional
            // offer, retain its final paid phase rather than inventing a price.
            val prices3250 = mutableMapOf<Pair<String, String>, String>()
            val selectedOffers3250 =
                mutableMapOf<Pair<String, String>, ProductDetails.SubscriptionOfferDetails>()
            val basePlans3250 = setOf(
                PlansCatalog3250.MONTHLY_BASE_3250, PlansCatalog3250.ANNUAL_BASE_3250
            )
            for (product3250: ProductDetails in productResult3250.productDetailsList) {
                if (product3250.productId !in setOf(
                        PlansCatalog3250.PRECAL_PRODUCT_3250,
                        PlansCatalog3250.COMPLETE_PRODUCT_3250
                    )) continue
                for (offer3250 in product3250.subscriptionOfferDetails.orEmpty()) {
                    if (offer3250.basePlanId !in basePlans3250) continue
                    val paid3250 = offer3250.pricingPhases.pricingPhaseList
                        .lastOrNull { it.priceAmountMicros > 0L } ?: continue
                    val key3250 = product3250.productId to offer3250.basePlanId
                    if (offer3250.offerId == null) {
                        prices3250[key3250] = paid3250.formattedPrice
                        selectedOffers3250[key3250] = offer3250
                    } else if (key3250 !in prices3250) {
                        prices3250[key3250] = paid3250.formattedPrice
                        selectedOffers3250[key3250] = offer3250
                    }
                }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                offers3250.clear()
                offers3250.putAll(selectedOffers3250)
                productDetails3250.clear()
                productResult3250.productDetailsList.forEach {
                    productDetails3250[it.productId] = it
                }
                for ((key3250, button3250) in buttons3250) {
                    val price3250 = prices3250[key3250]
                    val requiresComplete3250 =
                        requiredType3250 == PrecalTrialUsage3250.Type3250.DNP &&
                            key3250.first == PlansCatalog3250.PRECAL_PRODUCT_3250
                    button3250.isEnabled = price3250 != null && !requiresComplete3250
                    button3250.text = if (price3250 == null) {
                        getString(R.string.plans_play_unavailable)
                    } else if (requiresComplete3250) {
                        getString(R.string.plans_complete_required)
                    } else {
                        getString(
                            if (key3250.second == PlansCatalog3250.MONTHLY_BASE_3250)
                                R.string.plans_month_price_fmt else R.string.plans_year_price_fmt,
                            price3250
                        )
                    }
                }
                status3250.setText(
                    when (prices3250.size) {
                        4 -> R.string.plans_play_prices_loaded
                        0 -> R.string.plans_play_missing
                        else -> R.string.plans_play_partial
                    }
                )
                PrecalAnalytics3250.event3250(
                    this, "planes_play_consultados", "ofertas", prices3250.size.toString()
                )
                val priceStatus3250 = when (prices3250.size) {
                    4 -> "ok"
                    0 -> "sin_ofertas"
                    else -> "parcial"
                }
                PrecalAnalytics3250.track3250(
                    this, "planes_consulta_resultado", "planes", priceStatus3250,
                    if (prices3250.isEmpty()) "sin_ofertas" else "producto"
                )
                Log.i("PLANS_PLAY3250", "basePlansLoaded=" + prices3250.size +
                    "/4 products=" + productResult3250.productDetailsList.size)
            }
        }
    }

    private fun launchPurchase3250(key3250: Pair<String, String>) {
        val offer3250 = offers3250[key3250]
        val product3250 = productDetails3250[key3250.first]
        if (offer3250 == null || product3250 == null) {
            Toast.makeText(this, R.string.billing_offer_invalid, Toast.LENGTH_LONG).show()
            return
        }
        val productParams3250 = BillingFlowParams.ProductDetailsParams.newBuilder()
            .setProductDetails(product3250)
            .setOfferToken(offer3250.offerToken)
            .build()
        val result3250 = billingClient3250.launchBillingFlow(
            this,
            BillingFlowParams.newBuilder()
                .setProductDetailsParamsList(listOf(productParams3250))
                .build()
        )
        if (result3250.responseCode != BillingClient.BillingResponseCode.OK) {
            showPlayFailure3250(result3250.responseCode)
        }
    }

    private fun onPurchasesUpdated3250(
        billingResult3250: BillingResult,
        purchases3250: List<Purchase>
    ) {
        when (billingResult3250.responseCode) {
            BillingClient.BillingResponseCode.OK -> {
                val products3250 = PlayBilling3250.purchasedProductIds3250(purchases3250)
                val matchingType3250 = requiredType3250
                val hasAccess3250 = if (matchingType3250 == null) {
                    products3250.contains(PlansCatalog3250.PRECAL_PRODUCT_3250) ||
                        products3250.contains(PlansCatalog3250.COMPLETE_PRODUCT_3250)
                } else {
                    PlayBilling3250.hasEntitlement3250(matchingType3250, products3250)
                }
                if (hasAccess3250) {
                    PlayBilling3250.acknowledgeOwnedPurchases3250(
                        billingClient3250, purchases3250
                    ) {
                        runOnUiThread {
                            if (isFinishing || isDestroyed) return@runOnUiThread
                            PrecalAnalytics3250.track3250(
                                this, "suscripcion_compra_local", "billing", "ok", "producto"
                            )
                            setResult(RESULT_OK)
                            finish()
                        }
                    }
                } else if (purchases3250.any {
                        it.purchaseState == Purchase.PurchaseState.PENDING
                    }) {
                    Toast.makeText(this, R.string.billing_purchase_pending, Toast.LENGTH_LONG).show()
                } else {
                    Toast.makeText(this, R.string.billing_error_generic, Toast.LENGTH_LONG).show()
                }
            }

            BillingClient.BillingResponseCode.USER_CANCELED -> {
                Toast.makeText(this, R.string.billing_purchase_canceled, Toast.LENGTH_LONG).show()
            }

            else -> showPlayFailure3250(billingResult3250.responseCode)
        }
    }

    private fun showPlayFailure3250(code3250: Int) {
        PrecalAnalytics3250.track3250(this, "planes_consulta_error", "planes", "fallo", "servicio_play")
        // Codigo numerico de Billing, sin token de compra ni datos personales.
        PrecalAnalytics3250.event3250(this, "planes_codigo_error", "codigo", code3250.toString())
        Log.w("PLANS_PLAY3250", "Google Play service status=" + code3250)
        runOnUiThread {
            if (!isFinishing && !isDestroyed) {
                for (button3250 in buttons3250.values) {
                    button3250.isEnabled = false
                    button3250.setText(R.string.plans_play_unavailable)
                }
                status3250.setText(R.string.plans_play_error)
            }
        }
    }

    override fun onDestroy() {
        if (openedAtMs3250 != 0L) {
            PrecalAnalytics3250.track3250(this, "planes_cerrados", "planes", "cerrado", null,
                SystemClock.elapsedRealtime() - openedAtMs3250)
        }
        if (::billingClient3250.isInitialized) billingClient3250.endConnection()
        super.onDestroy()
    }
}
