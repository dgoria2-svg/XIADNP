package com.dg.precaldnp.ui

import android.app.AlertDialog
import android.content.Intent
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import com.dg.precaldnp.R
import com.dg.precaldnp.analytics.PrecalAnalytics3250
import com.dg.precaldnp.billing.PlayBilling3250
import com.dg.precaldnp.monetization.FirebaseUsage3250
import com.dg.precaldnp.monetization.PrecalTrialUsage3250

/** Called only for a valid result. An atomic usage event (or an active
 * complete subscription) authorizes revealing the result, including concurrent devices. */
internal class ResultUsageGate3250(
    private val activity: ComponentActivity,
    private val type: PrecalTrialUsage3250.Type3250
) {
    private var onAllowed: (() -> Unit)? = null
    private var root: View? = null
    private val plans = activity.registerForActivityResult(
        ActivityResultContracts.StartActivityForResult()
    ) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) allow()
        else activity.finish()
    }

    fun check(rootView: View, evidence: String?, allowed: () -> Unit) {
        root = rootView
        onAllowed = allowed
        rootView.visibility = View.INVISIBLE
        retry(evidence)
    }

    private fun retry(evidence: String?) {
        FirebaseUsage3250.recordUsage3250(type, evidence) { result ->
            if (activity.isFinishing || activity.isDestroyed) return@recordUsage3250
            val update = result.getOrNull()
            if (update == null) {
                retryDialog(evidence)
            } else if (update.recorded3250) {
                val name = if (type == PrecalTrialUsage3250.Type3250.PRECAL) "precal" else "dnp"
                PrecalAnalytics3250.event3250(activity, "uso_${name}_registrado", "restantes",
                    (PrecalTrialUsage3250.FREE_LIMIT_3250-update.count3250).coerceAtLeast(0).toString())
                allow()
            } else {
                PlayBilling3250.checkEntitlement3250(activity, type) { entitled ->
                    activity.runOnUiThread {
                        if (activity.isFinishing || activity.isDestroyed) return@runOnUiThread
                        when (entitled) {
                            true -> allow()
                            false -> plans.launch(Intent(activity, PlansActivity3250::class.java)
                                .putExtra(PlansActivity3250.EXTRA_REQUIRED_TYPE_3250,type.name))
                            null -> retryDialog(evidence)
                        }
                    }
                }
            }
        }
    }

    private fun retryDialog(evidence: String?) {
        AlertDialog.Builder(activity)
            .setMessage(R.string.plans_usage_unavailable)
            .setPositiveButton(R.string.billing_usage_retry) { _, _ -> retry(evidence) }
            .setNegativeButton(R.string.common_cancel) { _, _ -> activity.finish() }
            .setCancelable(false)
            .show()
    }

    private fun allow() {
        if (activity.isFinishing || activity.isDestroyed) return
        root?.visibility=View.VISIBLE
        onAllowed?.invoke()
        onAllowed=null
    }
}
