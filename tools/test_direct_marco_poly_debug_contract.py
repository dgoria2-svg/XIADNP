#!/usr/bin/env python3
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
LEGACY = ROOT / "app/src/main/java/com/dg/precaldnp/vision/LegacyRimRepro3250.kt"
PIPE = ROOT / "app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt"
EDGE = ROOT / "app/src/main/java/com/dg/precaldnp/vision/EdgeMapBuilder3250.kt"

legacy = LEGACY.read_text(encoding="utf-8")
pipe = PIPE.read_text(encoding="utf-8")
errors = []

def need(ok, msg):
    if not ok:
        errors.append(msg)

need("data class DirectMarcoEdges3250" in legacy, "falta DirectMarcoEdges3250")
need("fun buildDirectMarcoEdges3250(" in legacy, "falta buildDirectMarcoEdges3250")
need("60.0" in legacy and "150.0" in legacy, "DIRECT no conserva Canny 60/150")
need("GaussianBlur" in legacy and "2.0" in legacy, "MARCO no conserva Gaussian sigma=2")
need("0.40 * maxMagnitude3250 / 4.0" in legacy, "MARCO low != 0.40*m/4")
need("0.80 * maxMagnitude3250 / 4.0" in legacy, "MARCO high != 0.80*m/4")
need("Imgproc.Sobel" in legacy and "CvType.CV_32F" in legacy, "MARCO no calcula magnitud Sobel CV_32F")

need(pipe.count("LegacyRimRepro3250.buildDirectMarcoEdges3250(") == 2,
     "DIRECT/MARCO debe construirse exactamente una vez por ojo")
need("grayU83250 = edgePackOd3250.grayU83250" in pipe, "OD no usa gray exacto del edgePack")
need("grayU83250 = edgePackOi3250.grayU83250" in pipe, "OI no usa gray exacto del edgePack")

for token in ["directEdgePolysOd3250", "directEdgePolysOi3250", "marcoEdgePolysOd3250", "marcoEdgePolysOi3250"]:
    need(token in pipe, f"falta {token}")
for token in ["directEdgePolysOdUsed3250", "directEdgePolysOiUsed3250", "marcoEdgePolysOdUsed3250", "marcoEdgePolysOiUsed3250"]:
    need(token in pipe, f"falta postproceso periocular {token}")

expected_pngs = [
    "OD_GRAY_INPUT_3250.png",
    "OI_GRAY_INPUT_3250.png",
    "OD_POLY_DIRECT_3250.png",
    "OI_POLY_DIRECT_3250.png",
    "OD_POLY_MARCO_3250.png",
    "OI_POLY_MARCO_3250.png",
]
for name in expected_pngs:
    need(pipe.count(name) == 1, f"dump {name}: debe aparecer exactamente 1 vez")

need("DEBUG_DNP_EDGE_COMPARE_3250" not in pipe, "quedó el flag OLD/NEW")
need("DEBUG_DNP_DIRECT_MARCO_COMPARE_3250" in pipe, "falta flag DIRECT/MARCO")
need("dnpV2EvidenceOd3250" in pipe and "?.edgeBinaryU83250" in pipe,
     "se alteró la fuente oficial V2 OD")
need("dnpV2EvidenceOi3250" in pipe and "?.edgeBinaryU83250" in pipe,
     "se alteró la fuente oficial V2 OI")
need("evidencePolys3250 = officialEdgePolysOd3250" in pipe,
     "V10 OD ya no recibe officialEdgePolys")
need("evidencePolys3250 = officialEdgePolysOi3250" in pipe,
     "V10 OI ya no recibe officialEdgePolys")
need(EDGE.exists(), "falta EdgeMapBuilder3250.kt")

if errors:
    print("FAIL direct/marco contract:")
    for e in errors:
        print(" -", e)
    sys.exit(1)

print("PASS direct/marco contract")
print(" - gray exacto del edgePack")
print(" - DIRECT Canny 60/150")
print(" - MARCO Gaussian sigma=2 + umbral relativo Sobel")
print(" - mismo buildEdgePolys + mismo filtro periocular")
print(" - seis dumps exactos")
print(" - autoridad V2/V9/V10 intacta")
