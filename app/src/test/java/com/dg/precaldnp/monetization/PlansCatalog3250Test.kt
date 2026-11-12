package com.dg.precaldnp.monetization

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class PlansCatalog3250Test {
    @Test fun yearlyPricesAndDiscounts3250() {
        assertEquals(5, PlansCatalog3250.PRECAL_MONTHLY_USD_3250)
        assertEquals(48, PlansCatalog3250.PRECAL_ANNUAL_USD_3250)
        assertEquals(15, PlansCatalog3250.COMPLETE_MONTHLY_USD_3250)
        assertEquals(90, PlansCatalog3250.COMPLETE_ANNUAL_USD_3250)
        assertEquals(
            20, PlansCatalog3250.annualDiscountPercent3250(
                PlansCatalog3250.PRECAL_MONTHLY_USD_3250,
                PlansCatalog3250.PRECAL_ANNUAL_USD_3250
            )
        )
        assertEquals(
            50, PlansCatalog3250.annualDiscountPercent3250(
                PlansCatalog3250.COMPLETE_MONTHLY_USD_3250,
                PlansCatalog3250.COMPLETE_ANNUAL_USD_3250
            )
        )
    }

    @Test fun distinctProductsAndBasePlans3250() {
        assertNotEquals(PlansCatalog3250.PRECAL_PRODUCT_3250, PlansCatalog3250.COMPLETE_PRODUCT_3250)
        assertNotEquals(PlansCatalog3250.MONTHLY_BASE_3250, PlansCatalog3250.ANNUAL_BASE_3250)
    }
}
