from pathlib import Path

p = Path("app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt")
s = p.read_text(encoding="utf-8")


def replace_once(old: str, new: str, label: str) -> None:
    global s
    n = s.count(old)
    if n != 1:
        raise SystemExit(f"{label}: expected 1 occurrence, found {n}")
    s = s.replace(old, new, 1)


# 1) En esta corrida sólo queremos seis PNG de diagnóstico.
replace_once(
    "    private const val DEBUG_COLLECT_BURST_FUSED_EVIDENCE_3250 = true",
    "    private const val DEBUG_COLLECT_BURST_FUSED_EVIDENCE_3250 = false",
    "disable burst fused debug",
)
replace_once(
    "    private const val DEBUG_DNP_V2_RIM_EXPERIMENT_3250 = true",
    "    private const val DEBUG_DNP_V2_RIM_EXPERIMENT_3250 = false\n"
    "    private const val DEBUG_DNP_V2_SIX_IMAGES_3250 = true",
    "add six image debug flag",
)

# 2) Reactivar el clasificador estructural existente SIN FIL.
# Sólo usa geometría del contorno/ROI: arco, span, continuidad, gap y borde ROI.
filter_start = s.index("    private fun filterExtractedPolylineNoise3250(")
filter_end = s.index("    private fun filterPeriocularInternalPolys3250(", filter_start)

new_filter = '''    private fun filterExtractedPolylineNoise3250(
        eyeLabel3250: String,
        input3250: List<EdgeMapPolylineDebug3250.Polyline3250>,
        roiW3250: Int,
        roiH3250: Int
    ): List<EdgeMapPolylineDebug3250.Polyline3250> {
        if (input3250.isEmpty()) {
            Log.d(
                TAG,
                "POLY_STRUCTURAL_FILTER3250[$eyeLabel3250] input=0 kept=0 dropped=0 usesFil=false"
            )
            return emptyList()
        }

        val kept3250 = ArrayList<EdgeMapPolylineDebug3250.Polyline3250>(input3250.size)
        var dropped3250 = 0

        input3250.forEachIndexed { polyId3250, poly3250 ->
            val role3250 =
                classifyPrePolylineRole3250(
                    eyeLabel3250 = eyeLabel3250,
                    poly3250 = poly3250,
                    roiW3250 = roiW3250,
                    roiH3250 = roiH3250
                )

            if (role3250.structural3250) {
                kept3250 += poly3250
            } else {
                dropped3250++
                Log.d(
                    TAG,
                    "POLY_STRUCTURAL_DROP3250[$eyeLabel3250] polyId=$polyId3250 " +
                            "sector=${role3250.sector3250} reason=${role3250.reason3250} " +
                            "score=${fmt33250(role3250.score3250)} usesFil=false"
                )
            }
        }

        Log.d(
            TAG,
            "POLY_STRUCTURAL_FILTER3250[$eyeLabel3250] " +
                    "input=${input3250.size} kept=${kept3250.size} dropped=$dropped3250 " +
                    "usesFil=false authority=ROI_GEOMETRY_ONLY"
        )

        return kept3250
    }

'''
s = s[:filter_start] + new_filter + s[filter_end:]

# 3) POLY_USED se dibuja DESPUÉS de HARD + estructural + periocular,
# pero ANTES de buildCorrectedFilPriorFromFilInput3250.
anchor = "        val preSeedPupilOdLocal3250 = PointF("
if s.count(anchor) != 1:
    raise SystemExit(f"poly-used insert anchor: expected 1, found {s.count(anchor)}")

poly_dump = '''        // ==============================================================
        // DEBUG MINIMO: POLILINEAS REALMENTE USADAS POR RADIAL Y V10.
        // V2 -> HARD -> contornos -> estructural -> periocular.
        // Aca todavia NO se corrigio/anclo el FIL.
        // ==============================================================
        if (DEBUG_DNP_V2_SIX_IMAGES_3250) {
            val polyUsedOdResult3250 =
                EdgeMapPolylineDebug3250.Result3250(
                    polylines = officialEdgePolysOd3250,
                    width = edgePackOd3250.w3250,
                    height = edgePackOd3250.h3250
                )

            val polyUsedOiResult3250 =
                EdgeMapPolylineDebug3250.Result3250(
                    polylines = officialEdgePolysOi3250,
                    width = edgePackOi3250.w3250,
                    height = edgePackOi3250.h3250
                )

            traceStage3250("dnp_v2_poly_used_od_dump") {
                com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                    context = ctx,
                    edgeU8 = ByteArray(edgePackOd3250.w3250 * edgePackOd3250.h3250),
                    w = edgePackOd3250.w3250,
                    h = edgePackOd3250.h3250,
                    result = polyUsedOdResult3250,
                    name = "OD_POLY_USED_3250.png",
                    drawIndex = false,
                    strokePx = 2f,
                    pointRadiusPx = 0f,
                    maxItemsToLog = 0
                )
            }

            traceStage3250("dnp_v2_poly_used_oi_dump") {
                com.dg.precaldnp.vision.EdgeMapPolylineDebugRenderer3250.dump3250(
                    context = ctx,
                    edgeU8 = ByteArray(edgePackOi3250.w3250 * edgePackOi3250.h3250),
                    w = edgePackOi3250.w3250,
                    h = edgePackOi3250.h3250,
                    result = polyUsedOiResult3250,
                    name = "OI_POLY_USED_3250.png",
                    drawIndex = false,
                    strokePx = 2f,
                    pointRadiusPx = 0f,
                    maxItemsToLog = 0
                )
            }
        }

'''
s = s.replace(anchor, poly_dump + anchor, 1)

# 4) Radial: una imagen por ojo y las mismas officialEdgePolys.
n = s.count("debugDump3250 = DEBUG_DNP_V2_RIM_EXPERIMENT_3250")
if n != 2:
    raise SystemExit(f"radial debug flag: expected 2, found {n}")
s = s.replace(
    "debugDump3250 = DEBUG_DNP_V2_RIM_EXPERIMENT_3250",
    "debugDump3250 = DEBUG_DNP_V2_SIX_IMAGES_3250",
)
replace_once(
    'dumpName3250 = "IRIS_RADIAL_OD.png"',
    'dumpName3250 = "OD_IRIS_RADIAL_3250.png"',
    "rename radial OD",
)
replace_once(
    'dumpName3250 = "IRIS_RADIAL_OI.png"',
    'dumpName3250 = "OI_IRIS_RADIAL_3250.png"',
    "rename radial OI",
)

# 5) V10: habilitar sólo sus dos dumps, sin encender el debug general.
global_anchor = (
    '        if (DEBUG_SAVE_PIPELINE_DRAWINGS_3250) {\n'
    '            traceStage3250("global_fil_registration_od_dump") {'
)
replace_once(
    global_anchor,
    '        if (DEBUG_DNP_V2_SIX_IMAGES_3250) {\n'
    '            traceStage3250("global_fil_registration_od_dump") {',
    "enable V10-only dumps",
)
replace_once(
    'name3250 = "GLOBAL_FIL_OD_3250.png"',
    'name3250 = "OD_GLOBALFIL_V10_3250.png"',
    "rename V10 OD",
)
replace_once(
    'name3250 = "GLOBAL_FIL_OI_3250.png"',
    'name3250 = "OI_GLOBALFIL_V10_3250.png"',
    "rename V10 OI",
)

# Contratos del experimento.
required = [
    "DEBUG_COLLECT_BURST_FUSED_EVIDENCE_3250 = false",
    "DEBUG_DNP_V2_RIM_EXPERIMENT_3250 = false",
    "DEBUG_DNP_V2_SIX_IMAGES_3250 = true",
    "OD_POLY_USED_3250.png",
    "OI_POLY_USED_3250.png",
    "OD_IRIS_RADIAL_3250.png",
    "OI_IRIS_RADIAL_3250.png",
    "OD_GLOBALFIL_V10_3250.png",
    "OI_GLOBALFIL_V10_3250.png",
    "POLY_STRUCTURAL_FILTER3250",
    "usesFil=false authority=ROI_GEOMETRY_ONLY",
]
missing = [x for x in required if x not in s]
if missing:
    raise SystemExit(f"missing expected markers: {missing}")

if s.index("OD_POLY_USED_3250.png") > s.index("val filPriorOd3250 ="):
    raise SystemExit("POLY_USED was inserted after FIL prior correction")
if "radialSourcePolys3250 = officialEdgePolysOd3250" not in s:
    raise SystemExit("Radial OD no longer uses officialEdgePolysOd3250")
if "radialSourcePolys3250 = officialEdgePolysOi3250" not in s:
    raise SystemExit("Radial OI no longer uses officialEdgePolysOi3250")
if s.count("evidencePolys3250 = officialEdgePolysOd3250") < 1:
    raise SystemExit("V10 OD no longer uses officialEdgePolysOd3250")
if s.count("evidencePolys3250 = officialEdgePolysOi3250") < 1:
    raise SystemExit("V10 OI no longer uses officialEdgePolysOi3250")

p.write_text(s, encoding="utf-8")
print("patch_six_debug.py: OK")
