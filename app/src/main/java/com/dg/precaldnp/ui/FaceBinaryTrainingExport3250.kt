package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.PointF
import android.net.Uri
import android.util.Log
import androidx.core.content.FileProvider
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Exportador experimental, aislado del cálculo métrico. Solo copia binarios
 * YA generados por Precal y el edge binario REAL derivado de RGB Face.
 * Nunca guarda el rostro RGB ni ejecuta otro detector.
 */
internal object FaceBinaryTrainingExport3250 {
    private const val TAG = "FACE_BIN_EXPORT3250"

    fun create3250(
        ctx: Context,
        prior: PrecalFrontalPrior3250,
        evidence: WorkMaskRgbEvidence3250.Evidence3250,
        work: OpenCvWorkMaskAudit3250.Work3250,
        fullWidth: Int,
        fullHeight: Int,
        pupils: DnpFacePipeline3250.PupilsMidPack3250,
        precalBridgeMidpointPx: PointF,
        faceMidlineRoiAtBridgeRowPx: PointF
    ): String {
        val roi = evidence.roi3250
        val width = roi.width()
        val height = roi.height()
        require(width > 0 && height > 0 && fullWidth >= roi.right && fullHeight >= roi.bottom)
        require(evidence.edges3250.size == width * height &&
                work.raw3250.size == width * height &&
                work.mask3250.size == width * height &&
                work.roi3250 == roi) { "FACE_BINARY_EXPORT_ROI_MISMATCH" }
        require(precalBridgeMidpointPx.x.isFinite() && precalBridgeMidpointPx.y.isFinite() &&
                faceMidlineRoiAtBridgeRowPx.x.isFinite() && faceMidlineRoiAtBridgeRowPx.y.isFinite() &&
                precalBridgeMidpointPx.x in 0f..prior.width3250.toFloat() &&
                precalBridgeMidpointPx.y in 0f..prior.height3250.toFloat() &&
                faceMidlineRoiAtBridgeRowPx.x in 0f..width.toFloat() &&
                faceMidlineRoiAtBridgeRowPx.y in 0f..height.toFloat()) {
            "MATCHNET_INVALID_REAL_BRIDGE_MIDLINE_ANCHOR"
        }
        require(prior.binaryUri3250.isNotBlank()) { "PRECAL_BINARY_MISSING" }

        val dir = File(ctx.cacheDir, "matchnet_face_export").apply { check(isDirectory || mkdirs()) }
        val zipFile = File.createTempFile("MATCHNET_PRECAL_FACE_", ".zip", dir)

        fun writeMask(zip: ZipOutputStream, name: String, source: ByteArray) {
            val pixels = IntArray(source.size) { if ((source[it].toInt() and 255) != 0) 0xffffffff.toInt() else 0xff000000.toInt() }
            val bitmap = Bitmap.createBitmap(pixels, width, height, Bitmap.Config.ARGB_8888)
            try {
                zip.putNextEntry(ZipEntry(name))
                // Compress directly into ZIP; binary values are NOT interpolated/resized.
                check(bitmap.compress(Bitmap.CompressFormat.PNG, 100, zip)) { "FACE_BINARY_PNG_FAILED" }
                zip.closeEntry()
            } finally { bitmap.recycle() }
        }

        fun copyPrecal(zip: ZipOutputStream, name: String, source: String?) {
            if (source.isNullOrBlank()) return
            val uri = Uri.parse(source)
            require(uri.scheme == "content" && uri.authority == "${ctx.packageName}.fileprovider") {
                "PRECAL_SOURCE_URI_INVALID: $name"
            }
            zip.putNextEntry(ZipEntry(name))
            ctx.contentResolver.openInputStream(uri)?.use { it.copyTo(zip) }
                ?: error("PRECAL_SOURCE_UNREADABLE: $name")
            zip.closeEntry()
        }
        try {
            ZipOutputStream(FileOutputStream(zipFile)).use { zip ->
                writeMask(zip, "face_rgb_edges.png", evidence.edges3250)
                writeMask(zip, "face_workmask.png", work.mask3250)
                writeMask(zip, "face_workmask_raw.png", work.raw3250)
                copyPrecal(zip, "precal_cross_veto.png", prior.binaryUri3250)
                copyPrecal(zip, "precal_raw.png", prior.rawBinaryUri3250)
                copyPrecal(zip, "precal_front_band.png", prior.fitBinaryUri3250)
                copyPrecal(zip, "precal_pose_fit.png", prior.poseFitBinaryUri3250)
                val metadata = JSONObject()
                    .put("schema", "DNPXIA_MATCHNET_REAL_V2")
                    .put("face_binary_source", "WorkMaskRgbEvidence3250.edges3250")
                    .put("face_processing", "RGB_SCHARR_NMS_HYSTERESIS_85_40")
                    .put("face_binary_interpolated", false)
                    .put("full_photo_width_px", fullWidth)
                    .put("full_photo_height_px", fullHeight)
                    .put("face_roi_global_xyxy", JSONArray().put(roi.left).put(roi.top).put(roi.right).put(roi.bottom))
                    .put("face_roi_width_px", width)
                    .put("face_roi_height_px", height)
                    .put("face_edge_count", evidence.edgeCount3250)
                    .put("face_p99_magnitude", evidence.rgbP99Magnitude3250.toDouble())
                    .put("precal_width_px", prior.width3250)
                    .put("precal_height_px", prior.height3250)
                    .put("precal_px_per_mm", prior.pxPerMm3250.toDouble())
                    .put("precal_reference_version", prior.referenceVersion3250)
                    .put("precal_normalization_roll_rad", prior.normalizationRollRad3250.toDouble())
                    .put("precal_bridge_gap_mm", prior.bridgeGapMm3250.toDouble())
                    // Same landmarks and bridge contacts already used by WorkMask SEED.
                    // They are NOT canvas centres and cannot be replaced by ROI width/2.
                    .put("precal_bridge_midpoint_px", JSONArray()
                        .put(precalBridgeMidpointPx.x.toDouble())
                        .put(precalBridgeMidpointPx.y.toDouble()))
                    .put("face_midline_roi_at_bridge_row_px", JSONArray()
                        .put(faceMidlineRoiAtBridgeRowPx.x.toDouble())
                        .put(faceMidlineRoiAtBridgeRowPx.y.toDouble()))
                    .put("face_midline_global_at_bridge_row_px", JSONArray()
                        .put((faceMidlineRoiAtBridgeRowPx.x + roi.left).toDouble())
                        .put((faceMidlineRoiAtBridgeRowPx.y + roi.top).toDouble()))
                    .put("match_anchor_contract", "PRECAL_BRIDGE_MIDPOINT_TO_FACE_MIDLINE_AT_BRIDGE_ROW")
                    // Observed landmarks are required to derive DNP from independent Face scale.
                    // Search seeds may be mirrored; never report them as real measured pupils.
                    .put("pupils_both_real", pupils.hadBothReal)
                    .put("pupil_od_real", if (pupils.odOkReal &&
                        pupils.pupilOdDet.x.isFinite() && pupils.pupilOdDet.y.isFinite())
                        JSONArray().put(pupils.pupilOdDet.x.toDouble()).put(pupils.pupilOdDet.y.toDouble())
                        else JSONObject.NULL)
                    .put("pupil_oi_real", if (pupils.oiOkReal &&
                        pupils.pupilOiDet.x.isFinite() && pupils.pupilOiDet.y.isFinite())
                        JSONArray().put(pupils.pupilOiDet.x.toDouble()).put(pupils.pupilOiDet.y.toDouble())
                        else JSONObject.NULL)
                    .put("pupil_coordinates", "FULL_FACE_PHOTO_GLOBAL_PIXELS; subtract face_roi_global_xyxy origin for ROI")
                    .put("precal_template_coordinates", "CENTER_RELATIVE_PRECAL_NORMALIZED_PIXEL")
                    .put("precal_template_points", JSONArray().apply {
                        prior.template3250.forEach { point ->
                            put(JSONArray().put(point.x3250.toDouble()).put(point.y3250.toDouble()))
                        }
                    })
                zip.putNextEntry(ZipEntry("metadata.json"))
                zip.write(metadata.toString(2).toByteArray(Charsets.UTF_8))
                zip.closeEntry()
            }
        } catch (error: Exception) {
            zipFile.delete()
            throw error
        }
        Log.i(TAG, "saved=true faceGrid=${width}x$height roi=$roi edges=${evidence.edgeCount3250} path=${zipFile.absolutePath}")
        return zipFile.absolutePath
    }

    fun share3250(ctx: Context, path: String) {
        val file = File(path).canonicalFile
        val root = File(ctx.cacheDir, "matchnet_face_export").canonicalFile
        require(file.parentFile == root && file.isFile && file.length() > 0L) { "MATCHNET_EXPORT_FILE_MISSING" }
        val uri = FileProvider.getUriForFile(ctx, "${ctx.packageName}.fileprovider", file)
        val intent = android.content.Intent(android.content.Intent.ACTION_SEND).apply {
            type = "application/zip"
            putExtra(android.content.Intent.EXTRA_STREAM, uri)
            addFlags(android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        ctx.startActivity(android.content.Intent.createChooser(intent, "Compartir binarios Face y Precal"))
    }
}
