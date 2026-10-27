package com.dg.precaldnp.ui

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Rect
import com.dg.precaldnp.vision.FilContourBuilder3250
import android.net.Uri
import android.util.Log
import com.dg.precaldnp.model.PrecalFrontalPrior3250
import com.dg.precaldnp.model.PrecalFrontalPrior3250.Point3250
import com.dg.precaldnp.vision.DnpRgbHvScoreIdentifier3250
import com.dg.precaldnp.vision.PrecalGuidedEvidence3250
import com.dg.precaldnp.vision.FaceDepthAudit3250

/**
 * Active PRECAL front registration -> registered Frame for white/cyan evidence.
 * This entrypoint does not draw images itself. The downstream pose matcher
 * exports exactly 3 optional scale comparisons while retaining the Z-only
 * registered mask as the official white/cyan source.
 * The method signature is kept for existing pipeline callers.
 */
object PrecalFrontGuessRenderer3250 {
    fun save3250(
        ctx3250: Context, still3250: Bitmap, roi3250: Rect,
        prior3250: PrecalFrontalPrior3250,
        od3250: Point3250, oi3250: Point3250, guess3250: Float,
        faceDepth3250: FaceDepthAudit3250? = null,
        poseRadialVeto3250: ByteArray? = null,
        irisOdDiameterPx3250: Float? = null,
        irisOiDiameterPx3250: Float? = null,
        captureId3250: String = "UNAVAILABLE",
        referenceSource3250: String = "MEASURED_PUPIL_LINE",
        odPupilReal3250: Boolean = true, oiPupilReal3250: Boolean = true,
        midlineXAt3250: ((Float) -> Float)? = null,
        photoFilOdMm3250:FilContourBuilder3250.ContourMm3250?=null,
        photoFilOiMm3250:FilContourBuilder3250.ContourMm3250?=null,
        onRegistered3250: (PrecalGuidedEvidence3250.Frame3250) -> Unit = {}
    ): String? = runCatching {
        require(prior3250.width3250 > 0 && prior3250.height3250 > 0 &&
            prior3250.filScaleY3250.isFinite() && prior3250.filScaleY3250 > 0f)
        val source3250 = ctx3250.contentResolver.openInputStream(
            Uri.parse(prior3250.binaryUri3250)
        )?.use { checkNotNull(BitmapFactory.decodeStream(it)) }
            ?: error("precal_front_file_missing")
        try {
            require(source3250.width == prior3250.width3250 &&
                source3250.height == prior3250.height3250)
            val raw3250 = DnpRgbHvScoreIdentifier3250.build3250(
                ctx3250, still3250, roi3250, "PRECAL_FRONT_GUESS"
            )
            onRegistered3250(PrecalNormalizedRegistration3250.register3250(
                ctx3250,raw3250.identifiedEdgeU83250,raw3250.width3250,raw3250.height3250,
                source3250,prior3250,od3250,oi3250,guess3250,roi3250,faceDepth3250,
                poseRadialVeto3250,referenceSource3250,odPupilReal3250,oiPupilReal3250,captureId3250,
                checkNotNull(midlineXAt3250){"Face sin midline"},
                photoFilOdMm3250,photoFilOiMm3250,still3250))
        } finally {
            source3250.recycle()
        }
        // Only the registered Frame is the active output, not a diagnostic URI.
        null
    }.getOrElse { error3250 ->
        Log.w("PRECAL_BILATERAL3250",
            "registered=false reason=${error3250.message}", error3250)
        null
    }
}

