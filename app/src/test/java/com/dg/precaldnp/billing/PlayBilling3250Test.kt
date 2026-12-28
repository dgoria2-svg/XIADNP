package com.dg.precaldnp.billing

import com.dg.precaldnp.monetization.PlansCatalog3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class PlayBilling3250Test {
    @Test fun oneSubscriptionGrantsBothModules3250() {
        for (type3250 in PrecalTrialUsage3250.Type3250.values()) {
            assertFalse(PlayBilling3250.hasEntitlement3250(type3250, emptySet()))
            assertFalse(PlayBilling3250.hasEntitlement3250(type3250, setOf("precaldnp_precal")))
            assertTrue(PlayBilling3250.hasEntitlement3250(
                type3250, setOf(PlansCatalog3250.COMPLETE_PRODUCT_3250)
            ))
        }
    }
}
