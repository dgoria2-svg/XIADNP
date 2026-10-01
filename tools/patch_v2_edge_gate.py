from pathlib import Path

LEGACY = Path('app/src/main/java/com/dg/precaldnp/vision/LegacyRimRepro3250.kt')
PIPE = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt')


def replace_once(text: str, old: str, new: str, label: str) -> str:
    count = text.count(old)
    if count != 1:
        raise RuntimeError(f'{label}: expected exactly 1 match, got {count}')
    return text.replace(old, new, 1)

legacy = LEGACY.read_text(encoding='utf-8')

legacy = replace_once(
    legacy,
    'import kotlin.math.abs\n',
    'import kotlin.math.abs\nimport kotlin.math.sqrt\n',
    'sqrt import',
)

legacy = replace_once(
    legacy,
    '    private const val MIN_COMPONENT_PIXELS_3250 = 80\n\n    data class Evidence3250(\n        val hEvidenceU83250: ByteArray,\n        val vEvidenceU83250: ByteArray,\n        val edgeBinaryU83250: ByteArray\n    )\n\n    fun buildEvidence3250(\n        grayU83250: ByteArray,\n        w3250: Int,\n        h3250: Int\n    ): Evidence3250 {\n',
    '''    private const val MIN_COMPONENT_PIXELS_3250 = 80\n\n    // DNP-only gate: V2 sigue encontrando; el criterio de EdgeMap vuelve a decidir.\n    // FINE se trata como evidencia fuerte. COARSE-only es débil y debe superar\n    // SOFT + coherencia local de orientación antes del connected-components final.\n    private const val V2_COHERENCE_RADIUS_3250 = 2 // 5x5\n    private const val V2_COHERENCE_MIN_NEIGHBORS_3250 = 2\n    private const val V2_ORIENTATION_COS_35_3250 = 0.8191520f\n\n    data class Evidence3250(\n        val hEvidenceU83250: ByteArray,\n        val vEvidenceU83250: ByteArray,\n        val edgeRawBinaryU83250: ByteArray,\n        val edgeBinaryU83250: ByteArray\n    )\n\n    fun buildEvidence3250(\n        grayU83250: ByteArray,\n        w3250: Int,\n        h3250: Int,\n        softVetoMaskU83250: ByteArray? = null,\n        debugTag3250: String = "V2"\n    ): Evidence3250 {\n''',
    'constants/data/signature',
)

legacy = replace_once(
    legacy,
    '        require(w3250 > 0 && h3250 > 0)\n        require(grayU83250.size == n3250)\n',
    '''        require(w3250 > 0 && h3250 > 0)\n        require(grayU83250.size == n3250)\n        require(softVetoMaskU83250 == null || softVetoMaskU83250.size == n3250) {\n            "V2_EDGE_GATE3250 soft mask size mismatch expected=$n3250 actual=${softVetoMaskU83250?.size}"\n        }\n''',
    'soft mask validation',
)

legacy = replace_once(
    legacy,
    '        val fineEdge3250 = Mat()\n        val coarseEdge3250 = Mat()\n        val combinedEdge3250 = Mat()\n',
    '        val fineEdge3250 = Mat()\n        val coarseEdge3250 = Mat()\n        val combinedEdge3250 = Mat()\n        val gatedEdge3250 = Mat()\n',
    'gated mat declaration',
)

old_block = '''            Core.bitwise_or(\n                fineEdge3250,\n                coarseEdge3250,\n                combinedEdge3250\n            )\n\n            val edgeBinaryU83250 =\n                keepConnectedComponents3250(\n                    binaryU83250 = combinedEdge3250,\n                    minPixels3250 = MIN_COMPONENT_PIXELS_3250\n                )\n\n            Evidence3250(\n                hEvidenceU83250 = hEvidenceU83250,\n                vEvidenceU83250 = vEvidenceU83250,\n                edgeBinaryU83250 = edgeBinaryU83250\n            )\n'''

new_block = '''            Core.bitwise_or(\n                fineEdge3250,\n                coarseEdge3250,\n                combinedEdge3250\n            )\n\n            // ---------------------------------------------------------\n            // DNP V2 EDGE GATE\n            //\n            // Conservamos el V2 literal como referencia RAW. Después:\n            // - FINE = fuerte: no lo mata SOFT ni coherencia.\n            // - COARSE-only = débil: SOFT puede vetarlo y además debe\n            //   tener >=2 vecinos con orientación <=35° y recorrido\n            //   preferentemente tangencial dentro de 5x5.\n            // - HARD sigue afuera, en DnpFacePipeline, después de este gate.\n            //\n            // No usa FIL, pupila, HBOX, VBOX, escala ni posición.\n            // ---------------------------------------------------------\n            val edgeRawBinaryU83250 =\n                keepConnectedComponents3250(\n                    binaryU83250 = combinedEdge3250,\n                    minPixels3250 = MIN_COMPONENT_PIXELS_3250\n                )\n\n            val fineU83250 = readU83250(fineEdge3250)\n            val coarseU83250 = readU83250(coarseEdge3250)\n            val gatedPreCcU83250 = ByteArray(n3250)\n\n            var fineStrongCount3250 = 0\n            var coarseWeakCount3250 = 0\n            var softBlockedWeak3250 = 0\n            var weakCoherentCount3250 = 0\n            var weakRejectedCoherence3250 = 0\n\n            fun isLocallyCoherentWeak3250(i3250: Int): Boolean {\n                val x3250 = i3250 % w3250\n                val y3250 = i3250 / w3250\n                val r3250 = V2_COHERENCE_RADIUS_3250\n\n                if (\n                    x3250 < r3250 || x3250 >= w3250 - r3250 ||\n                    y3250 < r3250 || y3250 >= h3250 - r3250\n                ) {\n                    return false\n                }\n\n                val gxLocal3250 = gxF3250[i3250]\n                val gyLocal3250 = gyF3250[i3250]\n                val magLocal3250 =\n                    sqrt((gxLocal3250 * gxLocal3250 + gyLocal3250 * gyLocal3250).toDouble())\n                        .toFloat()\n\n                if (magLocal3250 <= 1e-6f) return false\n\n                val nx3250 = gxLocal3250 / magLocal3250\n                val ny3250 = gyLocal3250 / magLocal3250\n                val tx3250 = -ny3250\n                val ty3250 = nx3250\n\n                var goodNeighbors3250 = 0\n\n                for (dy3250 in -r3250..r3250) {\n                    for (dx3250 in -r3250..r3250) {\n                        if (dx3250 == 0 && dy3250 == 0) continue\n\n                        val xx3250 = x3250 + dx3250\n                        val yy3250 = y3250 + dy3250\n                        val j3250 = yy3250 * w3250 + xx3250\n\n                        // Sólo vecinos que ya pertenecían al V2 literal.\n                        if ((edgeRawBinaryU83250[j3250].toInt() and 0xFF) == 0) continue\n\n                        val gx23250 = gxF3250[j3250]\n                        val gy23250 = gyF3250[j3250]\n                        val mag23250 =\n                            sqrt((gx23250 * gx23250 + gy23250 * gy23250).toDouble())\n                                .toFloat()\n\n                        if (mag23250 <= 1e-6f) continue\n\n                        val orientationDot3250 =\n                            abs(\n                                (gxLocal3250 * gx23250 + gyLocal3250 * gy23250) /\n                                        (magLocal3250 * mag23250)\n                            )\n\n                        if (orientationDot3250 < V2_ORIENTATION_COS_35_3250) continue\n\n                        val dxF3250 = dx3250.toFloat()\n                        val dyF3250 = dy3250.toFloat()\n                        val along3250 = abs(dxF3250 * tx3250 + dyF3250 * ty3250)\n                        val across3250 = abs(dxF3250 * nx3250 + dyF3250 * ny3250)\n\n                        if (along3250 < across3250) continue\n\n                        goodNeighbors3250++\n                        if (goodNeighbors3250 >= V2_COHERENCE_MIN_NEIGHBORS_3250) {\n                            return true\n                        }\n                    }\n                }\n\n                return false\n            }\n\n            for (i3250 in 0 until n3250) {\n                if ((edgeRawBinaryU83250[i3250].toInt() and 0xFF) == 0) continue\n\n                val fineStrong3250 =\n                    (fineU83250[i3250].toInt() and 0xFF) != 0\n\n                if (fineStrong3250) {\n                    gatedPreCcU83250[i3250] = 0xFF.toByte()\n                    fineStrongCount3250++\n                    continue\n                }\n\n                val coarseWeak3250 =\n                    (coarseU83250[i3250].toInt() and 0xFF) != 0\n\n                if (!coarseWeak3250) continue\n                coarseWeakCount3250++\n\n                val softMaskHit3250 =\n                    softVetoMaskU83250 != null &&\n                            (softVetoMaskU83250[i3250].toInt() and 0xFF) != 0\n\n                if (softMaskHit3250) {\n                    softBlockedWeak3250++\n                    continue\n                }\n\n                if (isLocallyCoherentWeak3250(i3250)) {\n                    gatedPreCcU83250[i3250] = 0xFF.toByte()\n                    weakCoherentCount3250++\n                } else {\n                    weakRejectedCoherence3250++\n                }\n            }\n\n            gatedEdge3250.create(h3250, w3250, CvType.CV_8UC1)\n            gatedEdge3250.put(0, 0, gatedPreCcU83250)\n\n            val edgeBinaryU83250 =\n                keepConnectedComponents3250(\n                    binaryU83250 = gatedEdge3250,\n                    minPixels3250 = MIN_COMPONENT_PIXELS_3250\n                )\n\n            Log.d(\n                TAG,\n                "V2_EDGE_GATE3250[$debugTag3250] " +\n                        "rawNZ=${countNonZero3250(edgeRawBinaryU83250)} " +\n                        "fineStrong=$fineStrongCount3250 " +\n                        "coarseWeak=$coarseWeakCount3250 " +\n                        "softBlockedWeak=$softBlockedWeak3250 " +\n                        "weakCoherent=$weakCoherentCount3250 " +\n                        "weakRejectedCoherence=$weakRejectedCoherence3250 " +\n                        "finalNZ=${countNonZero3250(edgeBinaryU83250)} " +\n                        "window=5x5 minNeighbors=$V2_COHERENCE_MIN_NEIGHBORS_3250 angle=35deg " +\n                        "usesFil=false usesPupil=false"\n            )\n\n            Evidence3250(\n                hEvidenceU83250 = hEvidenceU83250,\n                vEvidenceU83250 = vEvidenceU83250,\n                edgeRawBinaryU83250 = edgeRawBinaryU83250,\n                edgeBinaryU83250 = edgeBinaryU83250\n            )\n'''
legacy = replace_once(legacy, old_block, new_block, 'V2 gate block')

legacy = replace_once(
    legacy,
    '            combinedEdge3250.release()\n',
    '            combinedEdge3250.release()\n            gatedEdge3250.release()\n',
    'release gated mat',
)

LEGACY.write_text(legacy, encoding='utf-8')

pipeline = PIPE.read_text(encoding='utf-8')

pipeline = replace_once(
    pipeline,
    '''                LegacyRimRepro3250.buildEvidence3250(\n                    grayU83250 = edgePackOd3250.grayU83250,\n                    w3250 = edgePackOd3250.w3250,\n                    h3250 = edgePackOd3250.h3250\n                )\n''',
    '''                LegacyRimRepro3250.buildEvidence3250(\n                    grayU83250 = edgePackOd3250.grayU83250,\n                    w3250 = edgePackOd3250.w3250,\n                    h3250 = edgePackOd3250.h3250,\n                    softVetoMaskU83250 = edgeAnatomyMasksOd3250.softVetoU83250,\n                    debugTag3250 = "OD"\n                )\n''',
    'OD V2 call',
)

pipeline = replace_once(
    pipeline,
    '''                LegacyRimRepro3250.buildEvidence3250(\n                    grayU83250 = edgePackOi3250.grayU83250,\n                    w3250 = edgePackOi3250.w3250,\n                    h3250 = edgePackOi3250.h3250\n                )\n''',
    '''                LegacyRimRepro3250.buildEvidence3250(\n                    grayU83250 = edgePackOi3250.grayU83250,\n                    w3250 = edgePackOi3250.w3250,\n                    h3250 = edgePackOi3250.h3250,\n                    softVetoMaskU83250 = edgeAnatomyMasksOi3250.softVetoU83250,\n                    debugTag3250 = "OI"\n                )\n''',
    'OI V2 call',
)

pipeline = replace_once(
    pipeline,
    '                "DNP_EXPERIMENT_PY_V2_CLAHE_DUAL_CANNY_HARD_ANATOMY3250"\n',
    '                "DNP_EXPERIMENT_PY_V2_SOFT_COHERENCE_HARD3250"\n',
    'source label',
)

pipeline = replace_once(
    pipeline,
    '''                    "edgeMapPrecalUntouched=true " +\n                    "odV2RawNZ=${dnpV2EvidenceOd3250?.edgeBinaryU83250?.let(::countNzU83250) ?: -1} " +\n                    "odHardNZ=${countNzU83250(officialEdgeInputOdU83250)} " +\n                    "oiV2RawNZ=${dnpV2EvidenceOi3250?.edgeBinaryU83250?.let(::countNzU83250) ?: -1} " +\n                    "oiHardNZ=${countNzU83250(officialEdgeInputOiU83250)}"\n''',
    '''                    "edgeMapPrecalUntouched=true " +\n                    "odV2RawNZ=${dnpV2EvidenceOd3250?.edgeRawBinaryU83250?.let(::countNzU83250) ?: -1} " +\n                    "odGateNZ=${dnpV2EvidenceOd3250?.edgeBinaryU83250?.let(::countNzU83250) ?: -1} " +\n                    "odHardNZ=${countNzU83250(officialEdgeInputOdU83250)} " +\n                    "oiV2RawNZ=${dnpV2EvidenceOi3250?.edgeRawBinaryU83250?.let(::countNzU83250) ?: -1} " +\n                    "oiGateNZ=${dnpV2EvidenceOi3250?.edgeBinaryU83250?.let(::countNzU83250) ?: -1} " +\n                    "oiHardNZ=${countNzU83250(officialEdgeInputOiU83250)}"\n''',
    'DNP gate audit log',
)

PIPE.write_text(pipeline, encoding='utf-8')
print('patched LegacyRimRepro3250.kt and DnpFacePipeline3250.kt')
