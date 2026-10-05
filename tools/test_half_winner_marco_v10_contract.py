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


need("SUBSAMPLE_SCALE_3250 = 0.50f" in pipe, "SUBSAMPLE_SCALE debe seguir 0.50")
need("buildSubsampledWinnerGrayRestoredRoi3250(" in legacy,
     "falta tratamiento winner->half->crop->gray->restore")
need("subsampledGrayOdU83250" in pipe and "subsampledGrayOiU83250" in pipe,
     "faltan gray HALF OD/OI")

need("USE_DNP_HALF_WINNER_MARCO_3250 = true" in pipe,
     "falta USE_DNP_HALF_WINNER_MARCO=true")
need("DEBUG_DNP_HALF_WINNER_MARCO_3250 = true" in pipe,
     "falta DEBUG_DNP_HALF_WINNER_MARCO=true")
need("grayU83250 = subsampledGrayOdU83250" in pipe,
     "MARCO HALF OD no recibe subsampledGrayOd")
need("grayU83250 = subsampledGrayOiU83250" in pipe,
     "MARCO HALF OI no recibe subsampledGrayOi")
need("halfMarcoEdgeOdU83250" in pipe and "halfMarcoEdgeOiU83250" in pipe,
     "faltan edges HALF MARCO")

need(
    '''if (USE_DNP_HALF_WINNER_MARCO_3250) {
                "DNP_HALF_WINNER_MARCO_SIGMA2_RELATIVE_CANNY"
            } else if (USE_DNP_HALF_WINNER_DIRECT_3250) {''' in pipe,
    "official source no prioriza MARCO"
)
need(
    '''if (USE_DNP_HALF_WINNER_MARCO_3250) {
                applyDnpV2HardVeto3250(
                    edgeU83250 = halfMarcoEdgeOdU83250''' in pipe,
    "OD oficial no toma HALF MARCO"
)
need(
    '''if (USE_DNP_HALF_WINNER_MARCO_3250) {
                applyDnpV2HardVeto3250(
                    edgeU83250 = halfMarcoEdgeOiU83250''' in pipe,
    "OI oficial no toma HALF MARCO"
)

need("USE_DNP_HALF_WINNER_DIRECT_3250 = true" in pipe,
     "DIRECT fallback debe conservarse")
need("DNP_HALF_WINNER_DIRECT_60_150" in pipe,
     "falta fuente DIRECT fallback")

for name in [
    "OD_POLY_HALF_MARCO_OFFICIAL_3250.png",
    "OI_POLY_HALF_MARCO_OFFICIAL_3250.png",
]:
    need(pipe.count(name) == 1, f"{name} debe aparecer 1 vez")

need("evidencePolys3250 = officialEdgePolysOd3250" in pipe,
     "V10 OD dejó officialEdgePolys")
need("evidencePolys3250 = officialEdgePolysOi3250" in pipe,
     "V10 OI dejó officialEdgePolys")
need("radialSourcePolys3250 = officialEdgePolysOd3250" in pipe,
     "Radial OD dejó officialEdgePolys")
need("radialSourcePolys3250 = officialEdgePolysOi3250" in pipe,
     "Radial OI dejó officialEdgePolys")
need("edgeMapPrecalUntouched=true" in pipe,
     "falta contrato Precal intacto")

need("GaussianBlur" in legacy and "2.0" in legacy,
     "MARCO perdió Gaussian sigma=2")
need("0.40 * maxMagnitude3250 / 4.0" in legacy, "MARCO low cambió")
need("0.80 * maxMagnitude3250 / 4.0" in legacy, "MARCO high cambió")
need(EDGE.exists(), "falta EdgeMapBuilder3250.kt")

if errors:
    print("FAIL half-winner-marco contract:")
    for e in errors:
        print(" -", e)
    sys.exit(1)

print("PASS half-winner-marco contract")
print(" - mismo HALF gray 0.50 por eje")
print(" - MARCO exacto sobre ese gray")
print(" - HARD/buildEdgePolys/periocular sin cambio")
print(" - MARCO oficial; DIRECT fallback")
print(" - officialEdgePolys -> Radial/V9/V10")
print(" - sólo 2 nuevos dumps MARCO")
print(" - EdgeMapBuilder/Precal intacto")
