package com.dg.precaldnp.monetization

/**
 * IDs propuestos para crear en la Play Console de com.dg.precaldnp.
 * NUNCA son la autoridad del precio: la cifra de cobro la devuelve Google Play.
 * La compra permanece inhabilitada hasta validar tokens en backend autenticado.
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
