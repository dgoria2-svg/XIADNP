package com.dg.precaldnp.analytics

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics

/**
 * Embudo sin datos personales: no transmitir imágenes, recetas, DNP, FIL,
 * números de trabajo, información de pacientes ni tokens de compra.
 * "Compartir abierto" es apertura del selector; no confirma transferencia.
 */
object PrecalAnalytics3250 {
    private const val TAG = "PRECAL_ANALYTICS3250"
    private var missingFirebaseWarned3250 = false

    fun installScreenCounter3250(app3250: Application) {
        app3250.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (savedInstanceState == null) {
                    event3250(activity, "pantalla_abierta", "pantalla", activity.javaClass.simpleName)
                }
            }
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) {
                event3250(activity, "pantalla_vista", "pantalla", activity.javaClass.simpleName)
            }
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    fun event3250(context3250: Context, event3250: String, field3250: String? = null, value3250: String? = null) {
        require(event3250.matches(Regex("[a-z][a-z0-9_]{0,39}"))) {
            "Nombre de evento inválido: " + event3250
        }
        val params3250 = Bundle()
        if (field3250 != null && value3250 != null) {
            params3250.putString(field3250, value3250.take(90))
        }
        Log.i(TAG, "evento=" + event3250 + " " + (field3250 ?: ""))
        val configured3250 = runCatching {
            FirebaseApp.getApps(context3250.applicationContext).isNotEmpty()
        }.getOrDefault(false)
        if (!configured3250) {
            if (!missingFirebaseWarned3250) {
                missingFirebaseWarned3250 = true
                Log.w(TAG, "CONFIG_PENDIENTE: falta Firebase app com.dg.precaldnp; solo registro local Logcat")
            }
            return
        }
        runCatching {
            FirebaseAnalytics.getInstance(context3250.applicationContext)
                .logEvent(event3250, params3250)
        }.onFailure { Log.e(TAG, "No se pudo enviar evento " + event3250, it) }
    }
}
