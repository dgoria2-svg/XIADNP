package com.dg.precaldnp.ui

import android.content.ContentValues
import android.content.Context
import android.graphics.PointF
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.util.Log
import com.dg.precaldnp.vision.TemplateGeometryResult3250
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/** Diagnóstico del burst. Ninguno de estos datos participa en selección ni métricas. */
object PrecalBurstAudit3250 {
    private const val TAG3250 = "PRECAL_BURST_ARCHIVE3250"

    fun number3250(value3250: Double?): Any =
        value3250?.takeIf { it.isFinite() } ?: JSONObject.NULL

    fun array3250(values3250: DoubleArray): JSONArray = JSONArray().also { array3250 ->
        values3250.forEach { array3250.put(number3250(it)) }
    }

    private fun points3250(values3250: List<PointF>): JSONArray = JSONArray().also { array3250 ->
        values3250.forEach { point3250 ->
            array3250.put(JSONArray().put(number3250(point3250.x.toDouble())).put(number3250(point3250.y.toDouble())))
        }
    }

    fun geometry3250(geometry3250: TemplateGeometryResult3250): JSONObject {
        val h3250 = geometry3250.homography?.let { mat3250 ->
            if (mat3250.rows() == 3 && mat3250.cols() == 3) {
                DoubleArray(9).also { mat3250.get(0, 0, it) }
            } else null
        }
        return JSONObject()
            .put("ok", geometry3250.ok)
            .put("reason", geometry3250.reason)
            .put("template_version", geometry3250.templateVersion)
            .put("decoded_width_px", geometry3250.sourceWidthPx3250)
            .put("decoded_height_px", geometry3250.sourceHeightPx3250)
            .put("decoded_coordinates", "EXIF-oriented bitmap used by current rectifier")
            .put("markers_decoded_px", points3250(geometry3250.markerCentersOriginal))
            .put("markers_target_px", points3250(geometry3250.markerCentersTarget))
            .put("markers_rectified_px", points3250(geometry3250.markerCentersRectified))
            .put("homography_decoded_to_rectified_row_major", h3250?.let { array3250(it) } ?: JSONObject.NULL)
            .put("rectified_width_px", geometry3250.rectifiedBitmap?.width ?: JSONObject.NULL)
            .put("rectified_height_px", geometry3250.rectifiedBitmap?.height ?: JSONObject.NULL)
            .put("px_per_mm_used", number3250(geometry3250.pxPerMmUsed))
            .put("px_per_mm_markers_x", number3250(geometry3250.pxPerMmMarkersX))
            .put("px_per_mm_markers_y", number3250(geometry3250.pxPerMmMarkersY))
            .put("px_per_mm_circle", number3250(geometry3250.pxPerMmCircle))
            .put("circle_center_rectified_px", geometry3250.circleCenterRectified?.let {
                JSONArray().put(number3250(it.x.toDouble())).put(number3250(it.y.toDouble()))
            } ?: JSONObject.NULL)
            .put("circle_diameter_px", number3250(geometry3250.circleDiameterPx))
            .put("confidence", number3250(geometry3250.confidence))
    }

    /** Primero se conserva una copia privada durable; después se publica en Descargas. */
    fun save3250(
        context3250: Context,
        sessionId3250: String,
        frames3250: List<PrecalBurstZip3250.Frame3250>,
        manifest3250: JSONObject,
        extraFiles3250: Map<String, File> = emptyMap()
    ): String? {
        val privateZip3250 = File(File(context3250.filesDir, "precal_burst_audit_3250"), "$sessionId3250.zip")
        return try {
            PrecalBurstZip3250.write3250(privateZip3250, frames3250, manifest3250.toString(2), extraFiles3250)
            val uri3250 = runCatching { publishDownloads3250(context3250, privateZip3250) }
                .onFailure { Log.w(TAG3250, "downloads_failed privateCopy=${privateZip3250.absolutePath}", it) }
                .getOrNull()
            Log.i(TAG3250, "saved=true session=$sessionId3250 binaries=${frames3250.size} downloads=$uri3250 privateCopy=${privateZip3250.absolutePath}")
            uri3250?.toString() ?: privateZip3250.absolutePath
        } catch (error3250: Exception) {
            Log.e(TAG3250, "saved=false session=$sessionId3250 reason=${error3250.message}", error3250)
            null
        }
    }

    private fun publishDownloads3250(context3250: Context, zip3250: File): Uri {
        check(Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q)
        val resolver3250 = context3250.contentResolver
        val values3250 = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, zip3250.name)
            put(MediaStore.MediaColumns.MIME_TYPE, "application/zip")
            put(MediaStore.MediaColumns.RELATIVE_PATH, Environment.DIRECTORY_DOWNLOADS + "/DNPxIA/PrecalBurst")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
        }
        val uri3250 = checkNotNull(resolver3250.insert(MediaStore.Downloads.EXTERNAL_CONTENT_URI, values3250))
        try {
            checkNotNull(resolver3250.openOutputStream(uri3250)).use { output3250 ->
                zip3250.inputStream().use { it.copyTo(output3250) }
            }
            val completed3250 = ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }
            check(resolver3250.update(uri3250, completed3250, null, null) > 0) { "downloads_publish_failed" }
            return uri3250
        } catch (error3250: Exception) {
            runCatching { resolver3250.delete(uri3250, null, null) }
            throw error3250
        }
    }
}

