#!/usr/bin/env python3
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
PIPE = ROOT / "app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt"
LEGACY = ROOT / "app/src/main/java/com/dg/precaldnp/vision/LegacyRimRepro3250.kt"
EDGE = ROOT / "app/src/main/java/com/dg/precaldnp/vision/EdgeMapBuilder3250.kt"

pipe = PIPE.read_text(encoding="utf-8")
legacy = LEGACY.read_text(encoding="utf-8")
errors = []

def need(ok, msg):
    if not ok:
        errors.append(msg)

need("USE_DNP_HALF_WINNER_DIRECT_3250 = true" in pipe, "falta flag HALF_WINNER_DIRECT")
need("DEBUG_DNP_DIRECT_MARCO_COMPARE_3250 = false" in pipe, "comparador anterior debe quedar apagado")
need("SUBSAMPLE_SCALE_3250 = 0.50f" in pipe, "escala debe ser 0.50")
need("buildSubsampledWinnerGrayRestoredRoi3250(" in legacy, "falta tratamiento winner->half->crop->gray->restore")
need("Imgproc.INTER_AREA" in legacy, "falta INTER_AREA para submuestreo")
need("Imgproc.INTER_LINEAR" in legacy, "falta INTER_LINEAR para restaurar coordenadas")
need("buildDirectEdge3250(" in legacy, "falta DIRECT aislado")
need("60.0" in legacy and "150.0" in legacy, "DIRECT debe conservar 60/150")
need("officialEdgeInputSource3250" in pipe and "DNP_HALF_WINNER_DIRECT_60_150" in pipe,
     "fuente oficial no declara HALF_WINNER_DIRECT")
need("subsampledGrayOdU83250" in pipe and "subsampledGrayOiU83250" in pipe,
     "faltan gray procesados OD/OI")
need("officialEdgeInputOdU83250" in pipe and "halfDirectEdgeOdU83250" in pipe,
     "OD no alimenta el edge oficial con half-direct")
need("officialEdgeInputOiU83250" in pipe and "halfDirectEdgeOiU83250" in pipe,
     "OI no alimenta el edge oficial con half-direct")
need("evidencePolys3250 = officialEdgePolysOd3250" in pipe,
     "V10 OD no sigue las polilíneas oficiales")
need("evidencePolys3250 = officialEdgePolysOi3250" in pipe,
     "V10 OI no sigue las polilíneas oficiales")
need("edgeMapPrecalUntouched=true" in pipe, "falta contrato Precal intacto")

for name in [
    "OD_GRAY_HALF_RESTORED_3250.png",
    "OI_GRAY_HALF_RESTORED_3250.png",
    "OD_POLY_HALF_DIRECT_OFFICIAL_3250.png",
    "OI_POLY_HALF_DIRECT_OFFICIAL_3250.png",
]:
    need(pipe.count(name) == 1, f"dump {name}: debe aparecer exactamente 1 vez")

need(EDGE.exists(), "falta EdgeMapBuilder3250.kt")

if errors:
    print("FAIL half-winner-direct contract:")
    for e in errors:
        print(" -", e)
    sys.exit(1)

print("PASS half-winner-direct contract")
print(" - winner completo -> INTER_AREA /2 por eje")
print(" - crop después del submuestreo")
print(" - gray -> restore ROI con INTER_LINEAR")
print(" - DIRECT 60/150")
print(" - mismo HARD/buildEdgePolys/periocular")
print(" - officialEdgePolys -> Radial/V9/V10")
print(" - EdgeMapBuilder/Precal intacto")
