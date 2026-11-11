package com.dg.precaldnp.ui

import android.view.View
import android.widget.ImageView
import kotlin.random.Random

/**
 * Solo presentación. Nunca participa de CameraX, calibración, FIL, DNP ni resultados.
 *
 * Los WebP están empaquetados por separado en drawable-nodpi. La consulta dinámica
 * mantiene compilable esta rama incluso antes de adjuntar el paquete de imágenes.
 */
internal object MascotWaitingUi3250 {
    private const val TOTAL_VARIANTS_3250 = 18
    private var lastChoice3250 = -1

    @Synchronized
    private fun pick3250(): Int {
        val candidate = Random.nextInt(TOTAL_VARIANTS_3250)
        val selected = if (candidate == lastChoice3250) {
            (candidate + 1 + Random.nextInt(TOTAL_VARIANTS_3250 - 1)) % TOTAL_VARIANTS_3250
        } else candidate
        lastChoice3250 = selected
        return selected + 1
    }

    /**
     * Llamar solo al MOSTRAR el cartel de espera. No hay animaciones,
     * temporizadores, disco externo, peticiones de red ni decodificación en
     * los hilos de visión. Si no están los recursos, el spinner sigue funcionando.
     */
    fun chooseForWaiting3250(image: ImageView) {
        val name = "dnpxia_mascota_%02d".format(java.util.Locale.ROOT, pick3250())
        val resourceId = image.resources.getIdentifier(
            name, "drawable", image.context.packageName
        )
        if (resourceId == 0) {
            image.visibility = View.GONE
            return
        }
        image.setImageResource(resourceId)
        image.visibility = View.VISIBLE
        // Ilustración decorativa: los avisos reales se anuncian mediante TextView.
        image.importantForAccessibility = View.IMPORTANT_FOR_ACCESSIBILITY_NO
    }
}
