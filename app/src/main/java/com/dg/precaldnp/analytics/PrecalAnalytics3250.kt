package com.dg.precaldnp.analytics

import android.app.Activity
import android.app.Application
import android.content.Context
import android.os.Bundle
import android.util.Log
import com.google.firebase.FirebaseApp
import com.google.firebase.analytics.FirebaseAnalytics
import com.dg.precaldnp.ui.WelcomeActivity
import com.dg.precaldnp.ui.InstructionsActivity
import com.dg.precaldnp.ui.PrintTemplateActivity3250
import com.dg.precaldnp.ui.StillCaptureActivity
import com.dg.precaldnp.ui.ResultsPrecalActivity
import com.dg.precaldnp.ui.DnpFaceCaptureActivity
import com.dg.precaldnp.ui.ResultsActivity
import com.dg.precaldnp.ui.ManualBoxActivity3250
import com.dg.precaldnp.ui.WorkDataActivity3250
import com.dg.precaldnp.ui.LaboratoriesActivity3250
import com.dg.precaldnp.ui.PlansActivity3250

/**
 * Embudo sin datos personales: no transmitir imágenes, recetas, DNP, FIL,
 * números de trabajo, información de pacientes ni tokens de compra.
 * "Compartir abierto" es apertura del selector; no confirma transferencia.
 */
object PrecalAnalytics3250 {
    private const val TAG = "PRECAL_ANALYTICS3250"
    private var missingFirebaseWarned3250 = false

    /**
     * Etiquetas estables frente a ofuscacion R8.
     * Nunca usar javaClass.simpleName como dimension comercial en release.
     */
    private fun screenName3250(activity3250: Activity): String = when (activity3250) {
        is WelcomeActivity -> "inicio"
        is InstructionsActivity -> "instrucciones"
        is PrintTemplateActivity3250 -> "plantilla_a4"
        is StillCaptureActivity -> "captura_precal"
        is ResultsPrecalActivity -> "resultado_precal"
        is DnpFaceCaptureActivity -> "captura_dnp"
        is ResultsActivity -> "resultado_dnp"
        is ManualBoxActivity3250 -> "ajuste_manual"
        is WorkDataActivity3250 -> "pedido_laboratorio"
        is LaboratoriesActivity3250 -> "laboratorios"
        is PlansActivity3250 -> "planes"
        else -> "otra"
    }

    fun installScreenCounter3250(app3250: Application) {
        app3250.registerActivityLifecycleCallbacks(object : Application.ActivityLifecycleCallbacks {
            override fun onActivityCreated(activity: Activity, savedInstanceState: Bundle?) {
                if (savedInstanceState == null) {
                    event3250(activity, "pantalla_abierta", "pantalla", screenName3250(activity))
                }
            }
            override fun onActivityStarted(activity: Activity) = Unit
            override fun onActivityResumed(activity: Activity) {
                event3250(activity, "pantalla_vista", "pantalla", screenName3250(activity))
            }
            override fun onActivityPaused(activity: Activity) = Unit
            override fun onActivityStopped(activity: Activity) = Unit
            override fun onActivitySaveInstanceState(activity: Activity, outState: Bundle) = Unit
            override fun onActivityDestroyed(activity: Activity) = Unit
        })
    }

    /**
     * Embudo comercial y operativo con valores de baja cardinalidad.
     * No se aceptan IDs de personas, archivos, pedidos, imagenes ni tokens.
     * Los nombres de evento son estaticos en los puntos de invocacion.
     * Los eventos de compra de esta versión reflejan el estado devuelto por
     * Google Play en el dispositivo; no son verificación de servidor.
     */
    fun track3250(
        context3250: Context,
        event3250: String,
        module3250: String,
        status3250: String,
        detail3250: String? = null,
        durationMs3250: Long? = null
    ) {
        val valid3250 = event3250.matches(Regex("[a-z][a-z0-9_]{0,39}")) &&
            module3250 in setOf("inicio", "precal", "dnp", "laboratorio", "planes", "billing") &&
            status3250 in setOf("abierto", "iniciado", "ok", "fallo", "parcial", "sin_ofertas", "bloqueado", "cerrado") &&
            (detail3250 == null || detail3250 in setOf(
                "manual", "automatico", "fil_off", "front_on", "geometria",
                "escala", "sin_traza", "traza_invalida", "paquete",
                "fil", "pdf_oma", "sin_backend", "sin_ofertas", "servicio_play",
                "sin_resultado", "sin_archivo", "selector", "producto"
            ))
        if (!valid3250) {
            Log.e(TAG, "instrumentacion_invalida evento=" + event3250 + " modulo=" + module3250)
            return // No interrumpir una captura por un defecto de telemetria.
        }
        val params3250 = Bundle().apply {
            putString("modulo", module3250)
            putString("estado", status3250)
            detail3250?.let { putString("detalle", it) }
            durationMs3250?.takeIf { it >= 0L }?.let { putLong("duracion_ms", it.coerceAtMost(3_600_000L)) }
        }
        send3250(context3250, event3250, params3250)
    }

    /**
     * Evidencia local de BillingClient, JAMAS cobro validado ni acceso.
     * El servidor Google Play Developer API debe confirmar pago y titularidad.
     */
    fun localSubscriptionState3250(context3250: Context, product3250: String, state3250: String) {
        if (product3250 !in setOf("precaldnp_precal", "precaldnp_completo") ||
            state3250 !in setOf("comprado_sin_verificar", "pendiente_sin_verificar")
        ) {
            Log.e(TAG, "billing_estado_local_invalido")
            return
        }
        send3250(context3250, "billing_estado_local", Bundle().apply {
            putString("producto", product3250)
            putString("estado", state3250)
        })
    }

    /** Permite separar la variante local .uitest de la pista Play. */
    fun setChannel3250(context3250: Context) {
        val channel3250 = if (context3250.packageName.endsWith(".uitest")) "debug_local" else "play"
        if (FirebaseApp.getApps(context3250.applicationContext).isEmpty()) return
        runCatching {
            FirebaseAnalytics.getInstance(context3250.applicationContext)
                .setUserProperty("canal_app", channel3250)
        }.onFailure { Log.e(TAG, "No se pudo configurar canal_app", it) }
    }

    fun event3250(context3250: Context, event3250: String, field3250: String? = null, value3250: String? = null) {
        require(event3250.matches(Regex("[a-z][a-z0-9_]{0,39}"))) {
            "Nombre de evento inválido: " + event3250
        }
        val params3250 = Bundle()
        if (field3250 != null && value3250 != null) {
            params3250.putString(field3250, value3250.take(90))
        }
        send3250(context3250, event3250, params3250)
    }

    private fun send3250(context3250: Context, event3250: String, params3250: Bundle) {
        Log.i(TAG, "evento=" + event3250 + " campos=" + params3250.keySet().sorted().joinToString(","))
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
