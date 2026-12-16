package com.dg.precaldnp.model

import java.io.Serializable

/** Observed INTERNAL-side binary and measured FIL placements; diagnostic prior only. */
data class PrecalFrontalPrior3250(
    val binaryUri3250: String,
    val width3250: Int,
    val height3250: Int,
    val pxPerMm3250: Float,
    val template3250: List<Point3250>,
    val left3250: Fit3250,
    val right3250: Fit3250,
    val filScaleY3250: Float = 1f,
    val crossLeft3250: Point3250? = null,
    val crossRight3250: Point3250? = null,
    val radialLeft3250: List<Point3250?> = emptyList(),
    val radialRight3250: List<Point3250?> = emptyList(),
    val rawBinaryUri3250: String? = null,
    val excludedUri3250: String? = null,
    val sourceAuditUri3250: String? = null,
    val fitBinaryUri3250: String? = null,
    val referenceVersion3250: String = "legacy_no_cross_reference",
    // EXTRA independent pose sampling mask: never projected into white/cyan
    // evidence or used for FIL/OMA/shape. Optional for old captures/tests.
    val poseFitBinaryUri3250: String? = null,
    // Whole-crop normalization: pixels, FIL fits, crosses and radials share this frame.
    val normalizedFilAxes3250: Boolean = false,
    val normalizationRollRad3250: Float = 0f,
    val bridgeCenter3250: Point3250? = null,
    val bridgeGapMm3250: Float = Float.NaN,
    // Measured ONCE on the original normalized Precal binary, before FACE.
    // The symmetrical one-side estimate is identified separately in status.
    val nasalMeasurement3250: NasalMeasurement3250? = null,
    // Geometry belongs to the frame 00 frontal view, never the separate FIL exposure.
    val fullPhotoGeometry3250: PhotoProjectionGeometry3250? = null,
    // Observed PHYSICAL nasal walls, independent of FIL-Y and FACE RGB.
    // Keep the new optional argument LAST so old positional constructors work.
    val physicalBridge3250: PhysicalBridge3250? = null,
    // FACE experiment only: original RAW unrotated BOX and photographic Y delta.
    // Official Precal FIL / OMA dimensions are never changed by these references.
    val workmatchRawHboxMm3250: Float = Float.NaN,
    val workmatchRawVboxMm3250: Float = Float.NaN,
    val workmatchRawPhotoDeltaYMm3250: Float = Float.NaN,
    // Associates the experimental projected match with this exact Precal video.
    val workmatchPanoramaToken3250: String? = null,
    val frame00Bridge3250: Frame00Bridge3250? = null,
    // Debug only. Send the original decimal measurement independently of the buttons.
    val manualBaseC3250: Int? = null,
    val lensEvidenceC3250: String? = null
) : Serializable {
    /** Apparent distances on the A4 plane, without a depth or bevel correction. */
    data class Frame00Bridge3250(val openingMm:Float,val freeMm:Float,
        val leftWallMm:Float,val rightWallMm:Float,val support:Int):Serializable
    data class NasalSide3250(
        val thicknessMm3250: Float,
        val innerOffsetMm3250: Float,
        val outerOffsetMm3250: Float,
        val supportRows3250: Int,
        val testedRows3250: Int,
        val reason3250: String
    ) : Serializable
    data class NasalMeasurement3250(
        val left3250: NasalSide3250,
        val right3250: NasalSide3250,
        val bridgePrecalMm3250: Float,
        val bridgeCorrectedMm3250: Float,
        val correctionMm3250: Float,
        val status3250: String
    ) : Serializable
    data class PhysicalBridge3250(
        val filBridgeMm3250: Float,
        val minInternalWallsMm3250: Float,
        val minNasalFreeMm3250: Float,
        val filMinusInternalMm3250: Float,
        val leftWallMm3250: Float,
        val rightWallMm3250: Float,
        val leftCorrectionMm3250: Float,
        val rightCorrectionMm3250: Float,
        val proposedCorrectionMm3250: Float,
        val physicalOmaBridgeMm3250: Float,
        val status3250: String,
        val applied3250: Boolean = false
    ) : Serializable
    data class Point3250(val x3250: Float, val y3250: Float) : Serializable
    data class Fit3250(val center3250: Point3250, val angleRad3250: Float,
        val mirrored3250: Boolean, val support3250: Float) : Serializable
    companion object { const val EXTRA_3250 = "precal_frontal_prior_3250" }
}
