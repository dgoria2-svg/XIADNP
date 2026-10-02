from pathlib import Path

P = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt')
s = P.read_text(encoding='utf-8')

old = '''    private const val DEBUG_DNP_V2_RIM_EXPERIMENT_3250 = false\n    private const val DEBUG_DNP_V2_SIX_IMAGES_3250 = true\n'''
new = '''    private const val DEBUG_DNP_V2_RIM_EXPERIMENT_3250 = false\n    // Diagnostico temporal: exactamente 6 PNG = OLD poly OD/OI + NEW poly OD/OI + gray limpio OD/OI.\n    // Radial/V10 quedan sin dump en esta corrida para no mezclar evidencia.\n    private const val DEBUG_DNP_V2_SIX_IMAGES_3250 = false\n    private const val DEBUG_DNP_EDGE_COMPARE_3250 = true\n'''
if s.count(old) != 1:
    raise SystemExit(f'constant anchor count={s.count(old)}')
s = s.replace(old, new, 1)

anchor = '''        val preSeedPupilOdLocal3250 = PointF(\n'''
if s.count(anchor) != 1:
    raise SystemExit(f'preSeed anchor count={s.count(anchor)}')

block = r'''        // ==============================================================
        // DEBUG OLD vs NEW EDGEMAP - 6 IMAGENES EXACTAS
        //
        // 1 OD_POLY_OLD_EDGEMAP
        // 2 OI_POLY_OLD_EDGEMAP
        // 3 OD_POLY_NEW_V2
        // 4 OI_POLY_NEW_V2
        // 5 OD_GRAY_CLEAN
        // 6 OI_GRAY_CLEAN
        //
        // OLD y NEW atraviesan EXACTAMENTE el mismo post-proceso de polis:
        // buildEdgePolys (extract + estructural) + periocular.
        // La unica diferencia es la fuente de edge.
        // Esto NO cambia la autoridad del pipeline: officialEdgePolys sigue siendo V2.
        // ==============================================================
        if (DEBUG_DNP_EDGE_COMPARE_3250) {
            val oldEdgePolysOd3250 =
                buildEdgePolys3250(
                    eyeLabel3250 = "OD_OLD",
                    edgeU83250 = edgePackOd3250.detectorInputU83250,
                    w3250 = edgePackOd3250.w3250,
                    h3250 = edgePackOd3250.h3250,
                    roiLeft3250 = edgePackOd3250.roiRectGlobal3250.left,
                    roiTop3250 = edgePackOd3250.roiRectGlobal3250.top,
                    pxPerMmGuess3250 = filInputOd3250.pxPerMmGuess3250,
                    pupilGlobal3250 = pm.pupilOdForRoi
                )

            val oldEdgePolysOi3250 =
                buildEdgePolys3250(
                    eyeLabel3250 = "OI_OLD",
                    edgeU83250 = edgePackOi3250.detectorInputU83250,
                    w3250 = edgePackOi3250.w3250,
                    h3250 = edgePackOi3250.h3250,
                    roiLeft3250 = edgePackOi3250.roiRectGlobal3250.left,
                    roiTop3250 = edgePackOi3250.roiRectGlobal3250.top,
                    pxPerMmGuess3250 = filInputOi3250.pxPerMmGuess3250,
                    pupilGlobal3250 = pm.pupilOiForRoi
                )

            val oldEdgePolysOdUsed3250 =
                filterPeriocularInternalPolys3250(
                    eyeLabel3250 = "OD_OLD",
                    input3250 = oldEdgePolysOd3250.polylines,
                    protectedNasalFromAgws3250 = emptyList(),
                    roiW3250 = edgePackOd3250.w3250,
                    roiH3250 = edgePackOd3250.h3250,
                    pupilLocal3250 = edgePupilOdLocal3250,
                    eyeHardMaskU83250 = edgeAnatomyMasksOd3250.hardVetoU83250,
                    eyeSoftMaskU83250 = edgeAnatomyMasksOd3250.softVetoU83250,
                    pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
                )

            val oldEdgePolysOiUsed3250 =
                filterPeriocularInternalPolys3250(
                    eyeLabel3250 = "OI_OLD",
                    input3250 = oldEdgePolysOi3250.polylines,
                    protectedNasalFromAgws3250 = emptyList(),
                    roiW3250 = edgePackOi3250.w3250,
                    roiH3250 = edgePackOi3250.h3250,
                    pupilLocal3250 = edgePupilOiLocal3250,
                    eyeHardMaskU83250 = edgeAnatomyMasksOi3250.hardVetoU83250,
                    eyeSoftMaskU83250 = edgeAnatomyMasksOi3250.softVetoU83250,
                    pxPerMmGuess3250 = roiSrc.pxPerMmGuessFace
                )

            fun polyResult3250(
                polys3250: List<com.dg.precaldnp.vision.EdgeMapPolylineDebug3250.Polyline3250>,
                w3250: Int,
                h3250: Int
            ) =
                EdgeMapPolylineDebug3250.Result3250(
                    polylines = polys3250,
                    width = w3250,
                    height = h3250
                )

            val blankOd3250 = ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250)
            val blankOi3250 = ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250)

            // OLD EDGEMAP: polilineas finales despues de los mismos filtros.
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOd3250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                result = polyResult3250(oldEdgePolysOdUsed3250, edgePackOd3250.w3250, edgePackOd3250.h3250),
                name = "OD_POLY_OLD_EDGEMAP_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOi3250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                result = polyResult3250(oldEdgePolysOiUsed3250, edgePackOi3250.w3250, edgePackOi3250.h3250),
                name = "OI_POLY_OLD_EDGEMAP_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            // NEW V2: exactamente las polilineas que siguen alimentando el pipeline actual.
            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOd3250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                result = polyResult3250(officialEdgePolysOd3250, edgePackOd3250.w3250, edgePackOd3250.h3250),
                name = "OD_POLY_NEW_V2_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = blankOi3250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                result = polyResult3250(officialEdgePolysOi3250, edgePackOi3250.w3250, edgePackOi3250.h3250),
                name = "OI_POLY_NEW_V2_3250.png",
                drawIndex = false,
                strokePx = 2f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            // GRAY LIMPIO: ROI Y/gray exacto que alimenta ambos extractores.
            // Sin CLAHE, sin EdgeMap dibujado, sin mascaras pintadas, sin overlays.
            val emptyOdResult3250 = polyResult3250(emptyList(), edgePackOd3250.w3250, edgePackOd3250.h3250)
            val emptyOiResult3250 = polyResult3250(emptyList(), edgePackOi3250.w3250, edgePackOi3250.h3250)

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = edgePackOd3250.grayU83250,
                w = edgePackOd3250.w3250,
                h = edgePackOd3250.h3250,
                result = emptyOdResult3250,
                name = "OD_GRAY_CLEAN_3250.png",
                drawIndex = false,
                strokePx = 1f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                context = ctx,
                edgeU8 = edgePackOi3250.grayU83250,
                w = edgePackOi3250.w3250,
                h = edgePackOi3250.h3250,
                result = emptyOiResult3250,
                name = "OI_GRAY_CLEAN_3250.png",
                drawIndex = false,
                strokePx = 1f,
                pointRadiusPx = 0f,
                maxItemsToLog = 0
            )

            Log.d(
                TAG,
                "DNP_POLY_OLD_NEW_COMPARE3250 " +
                        "odOld=${oldEdgePolysOdUsed3250.size} odNew=${officialEdgePolysOd3250.size} " +
                        "oiOld=${oldEdgePolysOiUsed3250.size} oiNew=${officialEdgePolysOi3250.size} " +
                        "grayExactInput=true authorityUnchanged=V2"
            )
        }

'''
s = s.replace(anchor, block + anchor, 1)
P.write_text(s, encoding='utf-8')
print('patched DnpFacePipeline3250.kt for 6-image OLD/NEW/GRAY diagnostic')
