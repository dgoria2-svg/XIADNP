package com.dg.precaldnp.facepipeline.detection

import android.util.Log
import com.dg.precaldnp.facepipeline.common.DnpEyeLabel3250
import com.dg.precaldnp.vision.EdgeMapPolylineDebug3250

object RimEvidenceBuilder3250 {
    private const val TAG = "RimEvidenceBuilder3250"

    fun buildFromHoleBuckets3250(
        eyeLabel3250: DnpEyeLabel3250,
        rawPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

        nasalInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        nasalOuterPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

        temporalInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        temporalOuterPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

        topInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        topOuterPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

        bottomInnerPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        bottomOuterPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

        unclassifiedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,

        source3250: String,
        reason3250: String
    ): EyeRimEvidence3250 {
        val classifiedCount3250 =
            nasalInnerPolys3250.size +
                    nasalOuterPolys3250.size +
                    temporalInnerPolys3250.size +
                    temporalOuterPolys3250.size +
                    topInnerPolys3250.size +
                    topOuterPolys3250.size +
                    bottomInnerPolys3250.size +
                    bottomOuterPolys3250.size

        val innerCount3250 =
            nasalInnerPolys3250.size +
                    temporalInnerPolys3250.size +
                    topInnerPolys3250.size +
                    bottomInnerPolys3250.size

        val outerCount3250 =
            nasalOuterPolys3250.size +
                    temporalOuterPolys3250.size +
                    topOuterPolys3250.size +
                    bottomOuterPolys3250.size

        val totalConsidered3250 =
            classifiedCount3250 + unclassifiedPolys3250.size

        val unclassifiedDominates3250 =
            totalConsidered3250 > 0 &&
                    unclassifiedPolys3250.size > classifiedCount3250

        val validHoleClassification3250 =
            classifiedCount3250 > 0 &&
                    (innerCount3250 > 0 || outerCount3250 > 0) &&
                    !unclassifiedDominates3250

        val partial3250 =
            !(
                    nasalInnerPolys3250.isNotEmpty() &&
                            temporalInnerPolys3250.isNotEmpty() &&
                            (topInnerPolys3250.isNotEmpty() || bottomInnerPolys3250.isNotEmpty())
                    )

        Log.d(
            TAG,
            "RIM_HOLE_BUCKETS3250[${eyeLabel3250.wireName3250}] " +
                    "nasalInner=${nasalInnerPolys3250.size} " +
                    "nasalOuter=${nasalOuterPolys3250.size} " +
                    "temporalInner=${temporalInnerPolys3250.size} " +
                    "temporalOuter=${temporalOuterPolys3250.size} " +
                    "topInner=${topInnerPolys3250.size} " +
                    "topOuter=${topOuterPolys3250.size} " +
                    "bottomInner=${bottomInnerPolys3250.size} " +
                    "bottomOuter=${bottomOuterPolys3250.size} " +
                    "unclassified=${unclassifiedPolys3250.size} " +
                    "classified=$classifiedCount3250 " +
                    "inner=$innerCount3250 " +
                    "outer=$outerCount3250 " +
                    "validHoleClassification=$validHoleClassification3250 " +
                    "partial=$partial3250 " +
                    "source=$source3250 " +
                    "reason=$reason3250"
        )

        return EyeRimEvidence3250(
            eyeLabel3250 = eyeLabel3250,
            rawPolys3250 = rawPolys3250,

            nasalInnerPolys3250 = nasalInnerPolys3250,
            nasalOuterPolys3250 = nasalOuterPolys3250,

            temporalInnerPolys3250 = temporalInnerPolys3250,
            temporalOuterPolys3250 = temporalOuterPolys3250,

            topInnerPolys3250 = topInnerPolys3250,
            topOuterPolys3250 = topOuterPolys3250,

            bottomInnerPolys3250 = bottomInnerPolys3250,
            bottomOuterPolys3250 = bottomOuterPolys3250,

            unclassifiedPolys3250 = unclassifiedPolys3250,

            partial3250 = partial3250,
            validHoleClassification3250 = validHoleClassification3250,

            source3250 = source3250,
            reason3250 = reason3250
        )
    }
}