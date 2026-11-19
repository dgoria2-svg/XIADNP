package com.dg.precaldnp.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.FileProvider
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Exportación MANUAL de binarios Precal ya producidos por PrecalFrontalPriorCapture3250.
 * No ejecuta detectores, no modifica el FIL ni participa del camino de medición.
 * Sin fotografías RGB, nombres, órdenes, prescripciones ni identificadores de paciente.
 */
internal object PrecalTrainingBinaryExport3250 {
    fun createZip3250(ctx: Context, prior: PrecalFrontalPrior3250): Uri {
        require(prior.width3250 > 0 && prior.height3250 > 0)
        require(prior.pxPerMm3250.isFinite() && prior.pxPerMm3250 > 0f)
        require(prior.template3250.isNotEmpty())

        // La máscara principal del prior es el binario normalizado que consume Face.
        val sources = listOf(
            "precal_cross_veto.png" to prior.binaryUri3250,
            "precal_raw.png" to prior.rawBinaryUri3250,
            "precal_front_band.png" to prior.fitBinaryUri3250,
            "precal_pose_fit.png" to prior.poseFitBinaryUri3250,
            "precal_excluded.png" to prior.excludedUri3250
        )
        val required = sources.take(3)
        require(required.all { !it.second.isNullOrBlank() }) {
            "Faltan binarios obligatorios de Precal. Repetir la captura."
        }
        val metadata = JSONObject()
            .put("schema", "DNPXIA_PRECAL_BINARIES_V1")
            .put("source", "PrecalFrontalPrior3250")
            .put("normalized_frame", prior.normalizedFilAxes3250)
            .put("width_px", prior.width3250)
            .put("height_px", prior.height3250)
            .put("px_per_mm", prior.pxPerMm3250.toDouble())
            .put("reference_version", prior.referenceVersion3250)
            .put("normalization_roll_rad", prior.normalizationRollRad3250.toDouble())
            .put("bridge_gap_mm", prior.bridgeGapMm3250.toDouble().takeIf { it.isFinite() } ?: JSONObject.NULL)
            .put("template_coordinates", "normalized_precal_pixels_relative_to_template_center")
            .put("template_points", JSONArray().apply {
                prior.template3250.forEach { p ->
                    put(JSONArray().put(p.x3250.toDouble()).put(p.y3250.toDouble()))
                }
            })
            .put("files", JSONArray().apply {
                sources.filter { !it.second.isNullOrBlank() }.forEach { put(it.first) }
            })

        val folder = File(ctx.cacheDir, "share").apply { check(isDirectory || mkdirs()) }
        val target = File.createTempFile("PRECAL_BINARIOS_", ".zip", folder)
        try {
            ZipOutputStream(FileOutputStream(target)).use { zip ->
                for ((name, source) in sources) {
                    if (source.isNullOrBlank()) continue
                    val uri = Uri.parse(source)
                    // El origen es siempre un URI local de FileProvider generado por la app.
                    require(uri.scheme == "content" && uri.authority == "${ctx.packageName}.fileprovider") {
                        "Origen de binario inesperado: $name"
                    }
                    zip.putNextEntry(ZipEntry(name))
                    ctx.contentResolver.openInputStream(uri)?.use { it.copyTo(zip) }
                        ?: error("No se puede leer $name")
                    zip.closeEntry()
                }
                zip.putNextEntry(ZipEntry("metadata.json"))
                zip.write(metadata.toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
            return FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", target)
        } catch (e: Exception) {
            target.delete()
            throw e
        }
    }

    fun share3250(ctx: Context, prior: PrecalFrontalPrior3250) {
        val uri = createZip3250(ctx, prior)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(Intent.createChooser(intent, "Compartir binarios Precal para entrenamiento"))
    }
}
