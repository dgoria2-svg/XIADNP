#!/usr/bin/env python3
from pathlib import Path
import sys

r = Path(__file__).resolve().parents[1]
p = (r / "app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt").read_text(encoding="utf-8")
e = (r / "app/src/main/java/com/dg/precaldnp/vision/EdgeMapBuilder3250.kt").read_text(encoding="utf-8")

err = []
def need(ok, msg):
    if not ok:
        err.append(msg)

need("DEBUG_DNP_HALF_OLD_EDGEMAP_COMPARE_3250 = true" in p, "flag")
need("fun halfOldPack3250(" in p, "helper halfOldPack")
need("debugTag3250 = tag3250" in p, "helper pasa tag al EdgeMap oficial")
need('tag3250 = "OD_HALF_OLD_EDGEMAP"' in p, "OD edgeMap")
need('tag3250 = "OI_HALF_OLD_EDGEMAP"' in p, "OI edgeMap")
need("grayU83250 = subsampledGrayOdU83250" in p, "OD same half gray")
need("grayU83250 = subsampledGrayOiU83250" in p, "OI same half gray")
need("halfOldEdgePolysOd3250" in p and "halfOldEdgePolysOi3250" in p, "old polys")
need("halfOldOfficialPolysOd3250" in p and "halfOldOfficialPolysOi3250" in p, "old periocular")
need(p.count("OD_POLY_HALF_OLD_EDGEMAP_3250.png") == 1, "OD png")
need(p.count("OI_POLY_HALF_OLD_EDGEMAP_3250.png") == 1, "OI png")
need('"DNP_HALF_WINNER_MARCO_SIGMA2_RELATIVE_CANNY"' in p, "MARCO authority source")
need("evidencePolys3250 = officialEdgePolysOd3250" in p, "V10 OD authority")
need("evidencePolys3250 = officialEdgePolysOi3250" in p, "V10 OI authority")
need("authority=DIAGNOSTIC_ONLY" in p, "diagnostic only")
need("officialAuthority=$officialEdgeInputSource3250" in p, "official authority log")

need("private const val EDGEMAP_MAG_CAP_PCTL_3250 = 0.998f" in e, "p998")
need("private const val EDGEMAP_STRONG_3250 = 85" in e, "strong85")
need("private const val EDGEMAP_WEAK_FLOOR_3250 = 30" in e, "weak30")

if err:
    print("FAIL HALF->OLD EdgeMap:")
    for x in err:
        print(" -", x)
    sys.exit(1)

print("PASS HALF->OLD EdgeMap diagnostic contract")
print(" - mismo HALF gray")
print(" - EdgeMap oficial real via helper")
print(" - mismo HARD/SOFT")
print(" - mismas polys/periocular")
print(" - MARCO sigue siendo autoridad")
print(" - solo 2 PNG diagnosticos")
