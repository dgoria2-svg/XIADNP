package com.dg.precaldnp.util

import android.content.Context

/**
 * Recordatorio de la plantilla A4 para el inicio de la app.
 * Solo registra que el usuario indicó tenerla: no afirma una impresión verificada.
 */
object PrefsPrintTemplate3250 {
    private const val PREFS_3250 = "precaldnp_print_template_v1"
    private const val USER_HAS_TEMPLATE_3250 = "user_has_template"

    fun shouldShowOnStartup(context3250: Context): Boolean =
        !context3250.getSharedPreferences(PREFS_3250, Context.MODE_PRIVATE)
            .getBoolean(USER_HAS_TEMPLATE_3250, false)

    fun markUserHasTemplate3250(context3250: Context) {
        context3250.getSharedPreferences(PREFS_3250, Context.MODE_PRIVATE)
            .edit().putBoolean(USER_HAS_TEMPLATE_3250, true).apply()
    }
}
