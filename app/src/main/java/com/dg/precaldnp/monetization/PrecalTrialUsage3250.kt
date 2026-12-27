package com.dg.precaldnp.monetization

import android.content.Context
import android.util.Log
import java.security.MessageDigest

/**
 * Cuotas locales por funcionalidad. Suscripciones se consultan directamente con Google Play;
 * el contador y el acceso no se sincronizan entre dispositivos sin un backend.
 */
object PrecalTrialUsage3250 {
    const val FREE_LIMIT_3250 = 5
    private const val PREFS_3250 = "precal_trial_usage_3250"
    private const val TAG_3250 = "TRIAL_USAGE3250"

    enum class Type3250 { PRECAL, DNP }
    enum class Status3250 { COUNTED, DUPLICATE, EXHAUSTED, MISSING_EVIDENCE, PERSISTENCE_ERROR }

    data class Registration3250(
        val status3250: Status3250,
        val used3250: Int,
        val remaining3250: Int
    )

    fun snapshot3250(context3250: Context, type3250: Type3250): Registration3250 {
        val ids3250 = context3250.getSharedPreferences(PREFS_3250, Context.MODE_PRIVATE)
            .getStringSet("evidence_" + type3250.name, emptySet())
            .orEmpty()
        val used3250 = ids3250.size.coerceAtMost(FREE_LIMIT_3250)
        return Registration3250(Status3250.DUPLICATE, used3250, FREE_LIMIT_3250 - used3250)
    }

    fun requiresSubscription3250(context3250: Context, type3250: Type3250): Boolean =
        snapshot3250(context3250, type3250).remaining3250 == 0

    @Synchronized
    fun registerVisibleResult3250(
        context3250: Context, type3250: Type3250, evidence3250: String?
    ): Registration3250 {
        if (evidence3250.isNullOrBlank()) {
            Log.e(TAG_3250, "No se registra resultado sin evidencia estable: " + type3250.name)
            val state3250 = snapshot3250(context3250, type3250)
            return state3250.copy(status3250 = Status3250.MISSING_EVIDENCE)
        }
        val prefs3250 = context3250.getSharedPreferences(PREFS_3250, Context.MODE_PRIVATE)
        val key3250 = "evidence_" + type3250.name
        val usedKeys3250 = prefs3250.getStringSet(key3250, emptySet()).orEmpty().toMutableSet()
        val fingerprint3250 = MessageDigest.getInstance("SHA-256")
            .digest((type3250.name + "|" + evidence3250).toByteArray(Charsets.UTF_8))
            .joinToString("") { byte3250 -> "%02x".format(byte3250.toInt() and 0xff) }
        if (fingerprint3250 in usedKeys3250) {
            return Registration3250(
                Status3250.DUPLICATE, usedKeys3250.size,
                (FREE_LIMIT_3250 - usedKeys3250.size).coerceAtLeast(0)
            )
        }
        if (usedKeys3250.size >= FREE_LIMIT_3250) {
            return Registration3250(Status3250.EXHAUSTED, FREE_LIMIT_3250, 0)
        }
        val newKeys3250 = usedKeys3250.apply { add(fingerprint3250) }
        if (!prefs3250.edit().putStringSet(key3250, newKeys3250).commit()) {
            Log.e(TAG_3250, "No se pudo persistir el uso: " + type3250.name)
            return Registration3250(
                Status3250.PERSISTENCE_ERROR, usedKeys3250.size - 1,
                FREE_LIMIT_3250 - usedKeys3250.size + 1
            )
        }
        Log.i(TAG_3250, "Uso registrado: " + type3250.name + " total=" + newKeys3250.size)
        return Registration3250(
            Status3250.COUNTED, newKeys3250.size, FREE_LIMIT_3250 - newKeys3250.size
        )
    }
}
