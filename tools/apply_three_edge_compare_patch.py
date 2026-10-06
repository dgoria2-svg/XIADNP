#!/usr/bin/env python3
from pathlib import Path

PATH = Path("app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt")
text = PATH.read_text(encoding="utf-8")


def replace_once(old: str, new: str, label: str) -> None:
    global text
    count = text.count(old)
    assert count == 1, f"{label}: expected 1 exact match, found {count}"
    text = text.replace(old, new, 1)


old_constants = """    private const val DEBUG_DNP_DIRECT_MARCO_COMPARE_3250 = true
    private const val USE_DNP_HALF_WINNER_DIRECT_3250 = true
    private const val DEBUG_DNP_HALF_WINNER_DIRECT_3250 = false
    private const val USE_DNP_HALF_WINNER_MARCO_3250 = true
    private const val DEBUG_DNP_HALF_WINNER_MARCO_3250 = false
    private const val DEBUG_DNP_HALF_OLD_EDGEMAP_COMPARE_3250 = true
"""
new_constants = """    // Comparación aislada: HALF_MARCO + HALF_OLD contra la autoridad EdgeMap actual.
    private const val DEBUG_DNP_THREE_EDGE_COMPARE_3250 = true
"""
replace_once(old_constants, new_constants, "constants cleanup")

# El viejo V2 binario deja de competir como fuente. Se conserva el filtro
# periocular ya existente aguas abajo mediante USE_DNP_V2_RIM_EXPERIMENT_3250.
start = text.index("        val dnpV2EvidenceOd3250 =")
end = text.index("        val subsampledGrayOdU83250 =", start)
text = text[:start] + """        // ---------------------------------------------------------
        // GRAY HALF PARA CANDIDATOS DE COMPARACIÓN
        //
        // HALF_MARCO y HALF_OLD nacen de este gray submuestreado.
        // La autoridad no usa este gray: viene del EdgeMap actual.
        // ---------------------------------------------------------
""" + text[end:]

# DIRECT ya no es candidato ni autoridad.
direct_aliases = """        val halfDirectEdgeOdU83250 =
            halfDirectMarcoOd3250.directEdgeU83250

        val halfDirectEdgeOiU83250 =
            halfDirectMarcoOi3250.directEdgeU83250

"""
replace_once(direct_aliases, "", "remove DIRECT aliases")

# Autoridad explícita: salida actual de EdgeMapBuilder3250.
auth_start = text.index("        val officialEdgeInputSource3250 =")
build_polys_start = text.index("        fun buildEdgePolys3250(", auth_start)
auth_block = """        val officialEdgeInputSource3250 = \"EDGE_MAP_ACTUAL\"

        // Autoridad real del pipeline.
        // EdgeMapBuilder3250 ya recibió HARD/SOFT anatómicos al crear edgePack.
        val officialEdgeInputOdU83250 = edgePackOd3250.detectorInputU83250
        val officialEdgeInputOiU83250 = edgePackOi3250.detectorInputU83250

        Log.d(
            TAG,
            \"EDGE_AUTHORITY3250 \" +
                    \"source=$officialEdgeInputSource3250 \" +
                    \"odEdgeNZ=${countNzU83250(officialEdgeInputOdU83250)} \" +
                    \"oiEdgeNZ=${countNzU83250(officialEdgeInputOiU83250)} \" +
                    \"precalEdgeMapSharedButAlgorithmUntouched=true\"
        )

"""
text = text[:auth_start] + auth_block + text[build_polys_start:]

# Todos los comparadores viejos se sustituyen por un único bloque de tres fuentes.
compare_start = text.index("        if (DEBUG_DNP_HALF_OLD_EDGEMAP_COMPARE_3250) {")
compare_end = text.index("        val preSeedPupilOdLocal3250 = PointF(", compare_start)
compare_block = r'''        // ==============================================================
        // COMPARACIÓN ÚNICA DE FUENTES DE BORDE
        //
        // 1) HALF_MARCO      candidato
        // 2) HALF_OLD        candidato (score cardinal + coherencia + propagación)
        // 3) EDGE_MAP_ACTUAL autoridad real del pipeline
        //
        // Los tres terminan en buildEdgePolys + filtro periocular equivalente.
        // Este bloque no cambia la autoridad.
        // ==============================================================
        if (DEBUG_DNP_THREE_EDGE_COMPARE_3250) {
            fun grayU8Bitmap3250(grayU83250: ByteArray, w3250: Int, h3250: Int): Bitmap {
                require(grayU83250.size == w3250 * h3250)
                val argb3250 = IntArray(grayU83250.size)
                for (i3250 in grayU83250.indices) {
                    val g3250 = grayU83250[i3250].toInt() and 0xFF
                    argb3250[i3250] = Color.rgb(g3250, g3250, g3250)
                }
                return Bitmap.createBitmap(w3250, h3250, Bitmap.Config.ARGB_8888).apply {
                    setPixels(argb3250, 0, w3250, 0, 0, w3250, h3250)
                }
            }

            fun compareResult3250(
                polys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
                w3250: Int,
                h3250: Int
            ) = EdgeMapPolylineDebug3250.Result3250(
                polylines = polys3250,
                width = w3250,
                height = h3250
            )

            fun logEdgeCompare3250(
                eye3250: String,
                source3250: String,
                edgeU83250: ByteArray,
                rawPolys3250: Int,
                usedPolys3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
                w3250: Int,
                h3250: Int,
                authority3250: Boolean,
                graySource3250: String
            ) {
                var totalPts3250 = 0
                var longestPts3250 = 0
                var minX3250 = Float.POSITIVE_INFINITY
                var maxX3250 = Float.NEGATIVE_INFINITY
                var minY3250 = Float.POSITIVE_INFINITY
                var maxY3250 = Float.NEGATIVE_INFINITY

                for (poly3250 in usedPolys3250) {
                    longestPts3250 = max(longestPts3250, poly3250.pointsLocal.size)
                    for (p3250 in poly3250.pointsLocal) {
                        if (!p3250.x.isFinite() || !p3250.y.isFinite()) continue
                        totalPts3250++
                        minX3250 = min(minX3250, p3250.x)
                        maxX3250 = max(maxX3250, p3250.x)
                        minY3250 = min(minY3250, p3250.y)
                        maxY3250 = max(maxY3250, p3250.y)
                    }
                }

                val xSpanFrac3250 =
                    if (totalPts3250 > 0 && w3250 > 0) {
                        ((maxX3250 - minX3250) / w3250.toFloat()).coerceAtLeast(0f)
                    } else 0f

                val ySpanFrac3250 =
                    if (totalPts3250 > 0 && h3250 > 0) {
                        ((maxY3250 - minY3250) / h3250.toFloat()).coerceAtLeast(0f)
                    } else 0f

                Log.d(
                    TAG,
                    "EDGE_COMPARE3250[$eye3250][$source3250] " +
                            "authority=$authority3250 " +
                            "graySource=$graySource3250 " +
                            "edgeNZ=${countNzU83250(edgeU83250)} " +
                            "rawPolys=$rawPolys3250 usedPolys=${usedPolys3250.size} " +
                            "totalPts=$totalPts3250 longestPts=$longestPts3250 " +
                            "xSpanFrac=${fmt33250(xSpanFrac3250)} " +
                            "ySpanFrac=${fmt33250(ySpanFrac3250)}"
                )
            }

            fun logEdgeDelta3250(
                eye3250: String,
                candidate3250: String,
                candidateU83250: ByteArray,
                authorityU83250: ByteArray
            ) {
                require(candidateU83250.size == authorityU83250.size)
                var shared3250 = 0
                var candidateOnly3250 = 0
                var authorityOnly3250 = 0
                for (i3250 in candidateU83250.indices) {
                    val candidateOn3250 = (candidateU83250[i3250].toInt() and 0xFF) != 0
                    val authorityOn3250 = (authorityU83250[i3250].toInt() and 0xFF) != 0
                    when {
                        candidateOn3250 && authorityOn3250 -> shared3250++
                        candidateOn3250 -> candidateOnly3250++
                        authorityOn3250 -> authorityOnly3250++
                    }
                }
                Log.d(
                    TAG,
                    "EDGE_COMPARE_DELTA3250[$eye3250][$candidate3250->EDGE_MAP_ACTUAL] " +
                            "sharedNZ=$shared3250 " +
                            "candidateOnlyNZ=$candidateOnly3250 " +
                            "authorityOnlyNZ=$authorityOnly3250"
                )
            }

            // HALF_MARCO
            val halfMarcoOdHard3250 = applyDnpV2HardVeto3250(
                halfDirectMarcoOd3250.marcoEdgeU83250,
                edgeAnatomyMasksOd3250.hardVetoU83250
            )
            val halfMarcoOiHard3250 = applyDnpV2HardVeto3250(
                halfDirectMarcoOi3250.marcoEdgeU83250,
                edgeAnatomyMasksOi3250.hardVetoU83250
            )

            val halfMarcoRawPolysOd3250 = buildEdgePolys3250(
                "OD", halfMarcoOdHard3250,
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top,
                filInputOd3250.pxPerMmGuess3250, pm.pupilOdForRoi
            )
            val halfMarcoRawPolysOi3250 = buildEdgePolys3250(
                "OI", halfMarcoOiHard3250,
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top,
                filInputOi3250.pxPerMmGuess3250, pm.pupilOiForRoi
            )

            val halfMarcoUsedOd3250 = filterPeriocularInternalPolys3250(
                "OD", halfMarcoRawPolysOd3250.polylines, emptyList(),
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                edgePupilOdLocal3250,
                edgeAnatomyMasksOd3250.hardVetoU83250,
                edgeAnatomyMasksOd3250.softVetoU83250,
                roiSrc.pxPerMmGuessFace
            )
            val halfMarcoUsedOi3250 = filterPeriocularInternalPolys3250(
                "OI", halfMarcoRawPolysOi3250.polylines, emptyList(),
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                edgePupilOiLocal3250,
                edgeAnatomyMasksOi3250.hardVetoU83250,
                edgeAnatomyMasksOi3250.softVetoU83250,
                roiSrc.pxPerMmGuessFace
            )

            // HALF_OLD
            fun halfOldPack3250(
                grayU83250: ByteArray,
                w3250: Int,
                h3250: Int,
                hardU83250: ByteArray?,
                softU83250: ByteArray?,
                tag3250: String
            ): com.dg.precaldnp.vision.DnpHalfOldEdgeMap3250.RoiEdgePack3250 {
                val grayBmp3250 = grayU8Bitmap3250(grayU83250, w3250, h3250)
                return try {
                    com.dg.precaldnp.vision.DnpHalfOldEdgeMap3250.buildRoiEdgePackFromBitmap3250(
                        ctx3250 = null,
                        stillBmp = grayBmp3250,
                        roiRectGlobal3250 = android.graphics.Rect(0, 0, w3250, h3250),
                        debugTag3250 = tag3250,
                        vetoMaskRoiU83250 = hardU83250,
                        softVetoMaskRoiU83250 = softU83250
                    )
                } finally {
                    grayBmp3250.recycle()
                }
            }

            val halfOldPackOd3250 = halfOldPack3250(
                subsampledGrayOdU83250,
                edgePackOd3250.w3250,
                edgePackOd3250.h3250,
                edgeAnatomyMasksOd3250.hardVetoU83250,
                edgeAnatomyMasksOd3250.softVetoU83250,
                "OD_HALF_OLD"
            )
            val halfOldPackOi3250 = halfOldPack3250(
                subsampledGrayOiU83250,
                edgePackOi3250.w3250,
                edgePackOi3250.h3250,
                edgeAnatomyMasksOi3250.hardVetoU83250,
                edgeAnatomyMasksOi3250.softVetoU83250,
                "OI_HALF_OLD"
            )

            val halfOldRawPolysOd3250 = buildEdgePolys3250(
                "OD", halfOldPackOd3250.detectorInputU83250,
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                edgePackOd3250.roiRectGlobal3250.left, edgePackOd3250.roiRectGlobal3250.top,
                filInputOd3250.pxPerMmGuess3250, pm.pupilOdForRoi
            )
            val halfOldRawPolysOi3250 = buildEdgePolys3250(
                "OI", halfOldPackOi3250.detectorInputU83250,
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                edgePackOi3250.roiRectGlobal3250.left, edgePackOi3250.roiRectGlobal3250.top,
                filInputOi3250.pxPerMmGuess3250, pm.pupilOiForRoi
            )

            val halfOldUsedOd3250 = filterPeriocularInternalPolys3250(
                "OD", halfOldRawPolysOd3250.polylines, emptyList(),
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                edgePupilOdLocal3250,
                edgeAnatomyMasksOd3250.hardVetoU83250,
                edgeAnatomyMasksOd3250.softVetoU83250,
                roiSrc.pxPerMmGuessFace
            )
            val halfOldUsedOi3250 = filterPeriocularInternalPolys3250(
                "OI", halfOldRawPolysOi3250.polylines, emptyList(),
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                edgePupilOiLocal3250,
                edgeAnatomyMasksOi3250.hardVetoU83250,
                edgeAnatomyMasksOi3250.softVetoU83250,
                roiSrc.pxPerMmGuessFace
            )

            // DUMPS: dos gray de referencia + seis polilíneas (tres por ojo).
            val blankOd3250 = ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250)
            val blankOi3250 = ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250)

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                ctx, subsampledGrayOdU83250,
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                compareResult3250(emptyList(), edgePackOd3250.w3250, edgePackOd3250.h3250),
                "OD_GRAY_HALF_RESTORED_COMPARE_3250.png", false, 1f, 0f, 0
            )
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                ctx, subsampledGrayOiU83250,
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                compareResult3250(emptyList(), edgePackOi3250.w3250, edgePackOi3250.h3250),
                "OI_GRAY_HALF_RESTORED_COMPARE_3250.png", false, 1f, 0f, 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                ctx, blankOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250,
                compareResult3250(halfMarcoUsedOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250),
                "OD_POLY_HALF_MARCO_3250.png", false, 2f, 0f, 0
            )
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                ctx, blankOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250,
                compareResult3250(halfMarcoUsedOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250),
                "OI_POLY_HALF_MARCO_3250.png", false, 2f, 0f, 0
            )
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                ctx, blankOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250,
                compareResult3250(halfOldUsedOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250),
                "OD_POLY_HALF_OLD_3250.png", false, 2f, 0f, 0
            )
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                ctx, blankOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250,
                compareResult3250(halfOldUsedOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250),
                "OI_POLY_HALF_OLD_3250.png", false, 2f, 0f, 0
            )
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                ctx, blankOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250,
                compareResult3250(officialEdgePolysOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250),
                "OD_POLY_EDGE_MAP_ACTUAL_3250.png", false, 2f, 0f, 0
            )
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                ctx, blankOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250,
                compareResult3250(officialEdgePolysOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250),
                "OI_POLY_EDGE_MAP_ACTUAL_3250.png", false, 2f, 0f, 0
            )

            logEdgeCompare3250(
                "OD", "HALF_MARCO", halfMarcoOdHard3250,
                halfMarcoRawPolysOd3250.polylines.size, halfMarcoUsedOd3250,
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                authority3250 = false, graySource3250 = "HALF_RESTORED"
            )
            logEdgeCompare3250(
                "OI", "HALF_MARCO", halfMarcoOiHard3250,
                halfMarcoRawPolysOi3250.polylines.size, halfMarcoUsedOi3250,
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                authority3250 = false, graySource3250 = "HALF_RESTORED"
            )
            logEdgeCompare3250(
                "OD", "HALF_OLD", halfOldPackOd3250.detectorInputU83250,
                halfOldRawPolysOd3250.polylines.size, halfOldUsedOd3250,
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                authority3250 = false, graySource3250 = "HALF_RESTORED"
            )
            logEdgeCompare3250(
                "OI", "HALF_OLD", halfOldPackOi3250.detectorInputU83250,
                halfOldRawPolysOi3250.polylines.size, halfOldUsedOi3250,
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                authority3250 = false, graySource3250 = "HALF_RESTORED"
            )
            logEdgeCompare3250(
                "OD", "EDGE_MAP_ACTUAL", officialEdgeInputOdU83250,
                edgePolysOd3250.polylines.size, officialEdgePolysOd3250,
                edgePackOd3250.w3250, edgePackOd3250.h3250,
                authority3250 = true, graySource3250 = "FULL_ROI"
            )
            logEdgeCompare3250(
                "OI", "EDGE_MAP_ACTUAL", officialEdgeInputOiU83250,
                edgePolysOi3250.polylines.size, officialEdgePolysOi3250,
                edgePackOi3250.w3250, edgePackOi3250.h3250,
                authority3250 = true, graySource3250 = "FULL_ROI"
            )

            logEdgeDelta3250("OD", "HALF_MARCO", halfMarcoOdHard3250, officialEdgeInputOdU83250)
            logEdgeDelta3250("OI", "HALF_MARCO", halfMarcoOiHard3250, officialEdgeInputOiU83250)
            logEdgeDelta3250("OD", "HALF_OLD", halfOldPackOd3250.detectorInputU83250, officialEdgeInputOdU83250)
            logEdgeDelta3250("OI", "HALF_OLD", halfOldPackOi3250.detectorInputU83250, officialEdgeInputOiU83250)

            Log.d(
                TAG,
                "EDGE_COMPARE_SUMMARY3250 authority=EDGE_MAP_ACTUAL " +
                        "candidates=HALF_MARCO,HALF_OLD " +
                        "halfScale=$SUBSAMPLE_SCALE_3250 " +
                        "precalEdgeMapUntouched=true"
            )
        }

'''
text = text[:compare_start] + compare_block + text[compare_end:]

PATH.write_text(text, encoding="utf-8")
print("Applied three-edge compare patch")
