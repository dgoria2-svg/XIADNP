#!/usr/bin/env python3
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
LEGACY = ROOT / "app/src/main/java/com/dg/precaldnp/vision/LegacyRimRepro3250.kt"
EDGE = ROOT / "app/src/main/java/com/dg/precaldnp/vision/DnpHalfOldEdgeMap3250.kt"
SCORE = ROOT / "app/src/main/java/com/dg/precaldnp/vision/DnpCardinalScore3250.kt"

legacy = LEGACY.read_text(encoding="utf-8")
edge = EDGE.read_text(encoding="utf-8")
score = SCORE.read_text(encoding="utf-8") if SCORE.exists() else ""
errors = []

def need(ok, msg):
    if not ok:
        errors.append(msg)

need(SCORE.exists(), "falta DnpCardinalScore3250.kt")
need("object DnpCardinalScore3250" in score, "falta objeto de score común")
need("abs(gx23250 - gy23250) / den3250" in score, "falta peso cardinal |cos(2theta)|")
need("val scoreU83250" in score and "val hScoreU83250" in score and "val vScoreU83250" in score,
     "el pack debe conservar score/hScore/vScore")
need("WEAK_3250 = 40" in score and "STRONG_3250 = 85" in score,
     "umbrales score deben ser 40/85")

need("DnpCardinalScore3250.build3250(" in legacy,
     "DIRECT/MARCO no consumen score común")
need("directSourceU83250 = scorePack3250.scoreU83250" in legacy,
     "DIRECT no toma scoreU8")
need("marcoSourceU83250 = scorePack3250.scoreU83250" in legacy,
     "MARCO no toma scoreU8")

need("DnpCardinalScore3250.build3250(" in edge,
     "OLD EdgeMap no consume score común")
need("scorePack3250.scoreU83250" in edge,
     "OLD no usa scoreU8")
need("scorePack3250.strongMaskU83250" in edge and "scorePack3250.candidateMaskU83250" in edge,
     "OLD debe usar candidatos/strong del mismo score")
need("COHERENCIA LOCAL 5x5" in edge and "RECONSTRUCCIÓN ORIENTADA" in edge,
     "HALF_OLD perdió coherencia/propagación")

if errors:
    print("FAIL HALF common cardinal score contract:")
    for e in errors:
        print(" -", e)
    sys.exit(1)

print("PASS HALF common cardinal score contract")
print(" - HALF_DIRECT y HALF_MARCO consumen el mismo scoreU8")
print(" - HALF_OLD consume el mismo scoreU8 + coherencia + propagación")
print(" - cardinal: ejes=max, 45 grados=0")
print(" - thresholds 40/85")
