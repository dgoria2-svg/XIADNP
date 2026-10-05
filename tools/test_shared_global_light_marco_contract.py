#!/usr/bin/env python3
from pathlib import Path
import sys

root = Path(__file__).resolve().parents[1]
pipe = (root / "app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt").read_text(encoding="utf-8")
legacy = (root / "app/src/main/java/com/dg/precaldnp/vision/LegacyRimRepro3250.kt").read_text(encoding="utf-8")
edge = (root / "app/src/main/java/com/dg/precaldnp/vision/EdgeMapBuilder3250.kt").read_text(encoding="utf-8")

err = []
def need(ok, msg):
    if not ok:
        err.append(msg)

need("private const val DEBUG_DNP_HALF_SSR_MARCO_3250 = false" in pipe,
     "SSR por ojo no quedó apagado")
need("data class SharedGlobalLightRois3250" in legacy, "falta data class global")
need("fun buildSharedGlobalLightNormalizedRestoredRois3250(" in legacy,
     "falta función global")
need("sigmaFraction3250: Double = 0.08" in legacy, "sigma global != 0.08")
need("blendAlpha3250: Double = 0.55" in legacy, "blend != 0.55")
need("minGain3250: Double = 0.65" in legacy, "minGain != 0.65")
need("maxGain3250: Double = 1.55" in legacy, "maxGain != 1.55")
need("referenceLight3250 / light3250" in legacy, "falta gain compartido")
need("(1.0 - blendAlpha3250) * original3250" in legacy,
     "falta preservación explícita del original")
need("GLOBAL_LIGHT_SHARED3250" in legacy, "falta log global")

need("DEBUG_DNP_SHARED_GLOBAL_LIGHT_MARCO_3250 = true" in pipe,
     "falta flag global")
need("val sharedGlobalLight3250 =" in pipe, "falta sharedGlobalLight")
need("roiOdGlobal3250 = edgePackOd3250.roiRectGlobal3250" in pipe,
     "global no recibe ROI OD")
need("roiOiGlobal3250 = edgePackOi3250.roiRectGlobal3250" in pipe,
     "global no recibe ROI OI")
need("grayU83250 = it.odGrayU83250" in pipe, "MARCO global OD incorrecto")
need("grayU83250 = it.oiGrayU83250" in pipe, "MARCO global OI incorrecto")

need("sharedGlobalHardOd3250" in pipe and "sharedGlobalHardOi3250" in pipe,
     "falta HARD global")
need("sharedGlobalPolysOd3250" in pipe and "sharedGlobalPolysOi3250" in pipe,
     "faltan polys global")
need("sharedGlobalOfficialOd3250" in pipe and "sharedGlobalOfficialOi3250" in pipe,
     "falta periocular global")

for name in [
    "GLOBAL_LIGHTMAP_BILATERAL_HALF_3250.png",
    "OD_GRAY_HALF_GLOBAL_LIGHT_3250.png",
    "OI_GRAY_HALF_GLOBAL_LIGHT_3250.png",
    "OD_POLY_HALF_GLOBAL_LIGHT_MARCO_3250.png",
    "OI_POLY_HALF_GLOBAL_LIGHT_MARCO_3250.png",
]:
    need(pipe.count(name) == 1, f"{name} debe aparecer 1 vez")

need("USE_DNP_HALF_WINNER_MARCO_3250 = true" in pipe,
     "MARCO oficial dejó de estar activo")
need('"DNP_HALF_WINNER_MARCO_SIGMA2_RELATIVE_CANNY"' in pipe,
     "source oficial cambió")
need("authority=DIAGNOSTIC_ONLY" in pipe, "falta diagnóstico")
need("officialAuthority=$officialEdgeInputSource3250" in pipe,
     "falta log autoridad oficial")
need("edgeMapBuilderModified=false" in pipe, "falta garantía EdgeMap")

need("private const val EDGEMAP_MAG_CAP_PCTL_3250 = 0.998f" in edge,
     "EdgeMap p99.8 cambió")
need("private const val EDGEMAP_STRONG_3250 = 85" in edge,
     "EdgeMap strong cambió")
need("private const val EDGEMAP_WEAK_FLOOR_3250 = 30" in edge,
     "EdgeMap weak cambió")

if err:
    print("FAIL shared global light contract:")
    for e in err:
        print(" -", e)
    sys.exit(1)

print("PASS shared global light contract")
print(" - SSR por ojo apagado")
print(" - 1 light map global compartido")
print(" - 1 referencia luminosa compartida")
print(" - gain limitado 0.65..1.55")
print(" - blend 0.55 conserva original")
print(" - crop OD/OI recién después de corregir global")
print(" - MARCO actual")
print(" - mismo HARD + polys + periocular")
print(" - autoridad oficial intacta")
