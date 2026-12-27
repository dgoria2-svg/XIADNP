package com.dg.precaldnp.monetization

import android.content.Context
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [29]) // API 29 is XIADNP minSdk: never test with legacy Android 21.
class PrecalTrialUsage3250Test {
    private val ctx3250: Context get() = RuntimeEnvironment.getApplication()

    @Before fun reset3250() {
        ctx3250.getSharedPreferences("precal_trial_usage_3250", Context.MODE_PRIVATE)
            .edit().clear().commit()
    }

    @Test fun independentCounters3250() {
        for (i3250 in 1..5) {
            val p3250 = PrecalTrialUsage3250.registerVisibleResult3250(
                ctx3250, PrecalTrialUsage3250.Type3250.PRECAL, "precal_photo_" + i3250
            )
            assertEquals(PrecalTrialUsage3250.Status3250.COUNTED, p3250.status3250)
            assertEquals(5 - i3250, p3250.remaining3250)
        }
        val dnp3250 = PrecalTrialUsage3250.registerVisibleResult3250(
            ctx3250, PrecalTrialUsage3250.Type3250.DNP, "dnp_photo_1"
        )
        assertEquals(4, dnp3250.remaining3250)
        assertEquals(0, PrecalTrialUsage3250.snapshot3250(
            ctx3250, PrecalTrialUsage3250.Type3250.PRECAL).remaining3250)
    }

    @Test fun reenteringAndManualAdjustmentDoNotSpendAgain3250() {
        val first3250 = PrecalTrialUsage3250.registerVisibleResult3250(
            ctx3250, PrecalTrialUsage3250.Type3250.DNP, "original_photo_123"
        )
        val again3250 = PrecalTrialUsage3250.registerVisibleResult3250(
            ctx3250, PrecalTrialUsage3250.Type3250.DNP, "original_photo_123"
        )
        assertEquals(PrecalTrialUsage3250.Status3250.COUNTED, first3250.status3250)
        assertEquals(PrecalTrialUsage3250.Status3250.DUPLICATE, again3250.status3250)
        assertEquals(4, again3250.remaining3250)
    }

    @Test fun failedAndSixthResultDoNotConsume3250() {
        assertEquals(PrecalTrialUsage3250.Status3250.MISSING_EVIDENCE,
            PrecalTrialUsage3250.registerVisibleResult3250(
                ctx3250, PrecalTrialUsage3250.Type3250.PRECAL, null).status3250)
        assertEquals(false, PrecalTrialUsage3250.requiresSubscription3250(
            ctx3250, PrecalTrialUsage3250.Type3250.PRECAL))
        for (i3250 in 1..5) PrecalTrialUsage3250.registerVisibleResult3250(
            ctx3250, PrecalTrialUsage3250.Type3250.PRECAL, "image_" + i3250)
        assertEquals(true, PrecalTrialUsage3250.requiresSubscription3250(
            ctx3250, PrecalTrialUsage3250.Type3250.PRECAL))
        val sixth3250 = PrecalTrialUsage3250.registerVisibleResult3250(
            ctx3250, PrecalTrialUsage3250.Type3250.PRECAL, "image_6")
        assertEquals(PrecalTrialUsage3250.Status3250.EXHAUSTED, sixth3250.status3250)
        assertEquals(0, sixth3250.remaining3250)
    }
}
