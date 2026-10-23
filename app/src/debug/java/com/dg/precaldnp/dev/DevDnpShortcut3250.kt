package com.dg.precaldnp.dev

import android.app.Activity
import android.content.Intent
import android.graphics.PointF
import android.os.Bundle
import androidx.core.content.FileProvider
import com.dg.precaldnp.model.ShapeTraceResult
import com.dg.precaldnp.ui.DnpFaceCaptureActivity
import java.io.File

/**
 * Atajo de la versión de prueba: abre la captura de cara con el FIL de la lente 105
 * (trazador mecánico, HBOX 52.68 / VBOX 41.62) sin pasar por la hoja ni la captura del lente.
 * Sirve para recorrer captura de cara → espera → Resultado DNP → Ajustar BOX. Las medidas
 * no son reales salvo que el armazón fotografiado sea el de ese FIL.
 */
class DevDnpShortcut3250 : Activity() {

    companion object {
        private const val ASSET_FIL3250 = "dev/lens105_tracer.FIL"
        private const val ORDER_ID3250 = "105"
        private const val HBOX_MM3250 = 52.68f
        private const val VBOX_MM3250 = 41.62f
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)

        val fil3250 = File(cacheDir, "dev_lens105.FIL")
        assets.open(ASSET_FIL3250).use { input3250 ->
            fil3250.outputStream().use { input3250.copyTo(it) }
        }
        val filUri3250 = FileProvider.getUriForFile(this, "$packageName.fileprovider", fil3250)

        startActivity(Intent(this, DnpFaceCaptureActivity::class.java).apply {
            putExtra(DnpFaceCaptureActivity.EXTRA_FIL_URI, filUri3250)
            putExtra(DnpFaceCaptureActivity.EXTRA_FINAL_FIL_URI_3250, filUri3250)
            putExtra(DnpFaceCaptureActivity.EXTRA_ORDER_ID, ORDER_ID3250)
            // DnpFaceCapture solo usa la caja (HBOX/VBOX) del trazado de lente
            putExtra(
                DnpFaceCaptureActivity.EXTRA_SHAPE_TRACE,
                ShapeTraceResult(
                    pxPerMm = 1f,
                    srcWidth = 1,
                    srcHeight = 1,
                    outlinePx = listOf(PointF(0f, 0f)),
                    bboxWidthMm = HBOX_MM3250,
                    bboxHeightMm = VBOX_MM3250
                )
            )
        })
        finish()
    }
}
