package com.dg.precaldnp.ui

import android.view.View
import android.widget.ImageView
import com.dg.precaldnp.R
import kotlin.random.Random

/**
 * Presentación solamente: sin relación con captura, escala, FIL,
 * detección de aro o medición DNP.
 *
 * Recursos tipados para que un recurso faltante falle en compilación,
 * en vez de desaparecer silenciosamente durante la espera.
 */
internal object MascotWaitingUi3250 {
    private val mascotResources3250 = intArrayOf(
        R.drawable.dnpxia_mascota_01,
        R.drawable.dnpxia_mascota_02,
        R.drawable.dnpxia_mascota_03,
        R.drawable.dnpxia_mascota_04,
        R.drawable.dnpxia_mascota_05,
        R.drawable.dnpxia_mascota_06,
        R.drawable.dnpxia_mascota_07,
        R.drawable.dnpxia_mascota_08,
        R.drawable.dnpxia_mascota_09,
        R.drawable.dnpxia_mascota_10,
        R.drawable.dnpxia_mascota_11,
        R.drawable.dnpxia_mascota_12,
        R.drawable.dnpxia_mascota_13,
        R.drawable.dnpxia_mascota_14,
        R.drawable.dnpxia_mascota_15,
        R.drawable.dnpxia_mascota_16,
        R.drawable.dnpxia_mascota_17,
        R.drawable.dnpxia_mascota_18
    )
    private var previousIndex3250 = -1

    @Synchronized
    private fun nextIndex3250(): Int {
        val size = mascotResources3250.size
        val chosen = Random.nextInt(size)
        val index = if (chosen == previousIndex3250) {
            (chosen + 1 + Random.nextInt(size - 1)) % size
        } else {
            chosen
        }
        previousIndex3250 = index
        return index
    }

    /** Llamar exclusivamente desde el hilo UI, al abrir una espera. */
    fun chooseForWaiting3250(image: ImageView) {
        image.setImageResource(mascotResources3250[nextIndex3250()])
        image.visibility = View.VISIBLE
        // El TextView, no la ilustración, comunica el estado real al lector de pantalla.
        image.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
}
