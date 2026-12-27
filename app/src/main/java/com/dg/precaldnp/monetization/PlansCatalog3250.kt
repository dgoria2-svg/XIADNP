package com.dg.precaldnp.monetization

/**
 * IDs de productos y planes base configurados en Play Console para com.dg.precaldnp.
 * NUNCA son la autoridad del precio: la cifra de cobro la devuelve Google Play.
 * Las suscripciones activas se consultan en Google Play desde este dispositivo; la prueba es local.
 */
object PlansCatalog3250 {
    const val PRECAL_PRODUCT_3250 = "precaldnp_precal"
    const val COMPLETE_PRODUCT_3250 = "precaldnp_completo"
    const val MONTHLY_BASE_3250 = "monthly"
    const val ANNUAL_BASE_3250 = "annual"

    const val PRECAL_MONTHLY_USD_3250 = 5
    const val PRECAL_ANNUAL_USD_3250 = 48
    const val COMPLETE_MONTHLY_USD_3250 = 15
    const val COMPLETE_ANNUAL_USD_3250 = 90

    fun annualDiscountPercent3250(monthlyUsd3250: Int, yearlyUsd3250: Int): Int {
        require(monthlyUsd3250 > 0 && yearlyUsd3250 > 0)
        return (100 * (monthlyUsd3250 * 12 - yearlyUsd3250)) / (monthlyUsd3250 * 12)
    }
}
