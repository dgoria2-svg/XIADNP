package com.dg.precaldnp.ui

import android.os.Bundle
import android.os.SystemClock
import android.util.Log
import android.widget.Button
import android.widget.TextView
import android.widget.Toast
import androidx.activity.ComponentActivity
import com.android.billingclient.api.BillingClient
import com.android.billingclient.api.BillingClientStateListener
import com.android.billingclient.api.BillingResult
import com.android.billingclient.api.PendingPurchasesParams
import com.android.billingclient.api.ProductDetails
import com.android.billingclient.api.Purchase
import com.android.billingclient.api.QueryPurchasesParams
import com.android.billingclient.api.QueryProductDetailsParams
import com.dg.precaldnp.R
import com.dg.precaldnp.analytics.PrecalAnalytics3250
import com.dg.precaldnp.monetization.PlansCatalog3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250

/**
 * Pantalla informativa y consulta REAL de planes en Play.
 * El checkout NO está conectado: sin validación de servidor sería irresponsable
 * cobrar al usuario. No simular derechos de compra con el estado del dispositivo.
 */
class PlansActivity3250 : ComponentActivity() {
    private val buttons3250 = mutableMapOf<Pair<String, String>, Button>()
    private lateinit var billingClient3250: BillingClient
    private lateinit var trial3250: TextView
    private lateinit var status3250: TextView
    private var openedAtMs3250: Long = 0L

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        setContentView(R.layout.activity_plans_3250)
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
                // La pantalla es consulta de oferta: no iniciar compra sin backend seguro.
                PrecalAnalytics3250.event3250(
                    this, "plan_seleccionado", "plan",
                    selected3250.first + "_" + selected3250.second
                )
                // Seleccionar un plan NO inicia un cobro.
                PrecalAnalytics3250.track3250(this, "pago_no_disponible", "billing", "bloqueado", "sin_backend")
                Toast.makeText(this, R.string.plans_not_purchasable, Toast.LENGTH_LONG).show()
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
    }

    private fun connectToPlay3250() {
        PrecalAnalytics3250.track3250(this, "planes_consulta_iniciada", "planes", "iniciado", "producto")
        billingClient3250 = BillingClient.newBuilder(this)
            .setListener { _, _ -> Unit } // No hay compras iniciadas desde esta pantalla.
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

    /**
     * Prueba de compra visible en este dispositivo, NO un pago confirmado.
     * Solo registra producto y estado; nunca purchaseToken, pedido o persona.
     * No modifica permisos de acceso ni reconoce (ACK) compras.
     */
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
            val nativeBase3250 = mutableSetOf<Pair<String, String>>()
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
                        nativeBase3250.add(key3250)
                    } else if (key3250 !in prices3250) {
                        prices3250[key3250] = paid3250.formattedPrice
                    }
                }
            }
            runOnUiThread {
                if (isFinishing || isDestroyed) return@runOnUiThread
                for ((key3250, button3250) in buttons3250) {
                    val price3250 = prices3250[key3250]
                    button3250.isEnabled = price3250 != null
                    button3250.text = if (price3250 == null) {
                        getString(R.string.plans_play_unavailable)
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
