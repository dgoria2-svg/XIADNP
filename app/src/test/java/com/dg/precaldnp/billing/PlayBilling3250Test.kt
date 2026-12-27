package com.dg.precaldnp.billing

import com.dg.precaldnp.monetization.PlansCatalog3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayBilling3250Test {
    @Test fun subscriptionPlansGrantOnlyTheirIncludedMeasurements3250() {
        assertTrue(
            PlayBilling3250.hasEntitlement3250(
                PrecalTrialUsage3250.Type3250.PRECAL,
                setOf(PlansCatalog3250.PRECAL_PRODUCT_3250)
            )
        )
        assertTrue(
            PlayBilling3250.hasEntitlement3250(
                PrecalTrialUsage3250.Type3250.PRECAL,
                setOf(PlansCatalog3250.COMPLETE_PRODUCT_3250)
            )
        )
        assertFalse(
            PlayBilling3250.hasEntitlement3250(
                PrecalTrialUsage3250.Type3250.DNP,
                setOf(PlansCatalog3250.PRECAL_PRODUCT_3250)
            )
        )
        assertTrue(
            PlayBilling3250.hasEntitlement3250(
                PrecalTrialUsage3250.Type3250.DNP,
                setOf(PlansCatalog3250.COMPLETE_PRODUCT_3250)
            )
        )
    }
}
