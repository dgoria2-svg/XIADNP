#!/usr/bin/env python3
from pathlib import Path
import sys
r=Path(__file__).resolve().parents[1]
p=(r/'app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt').read_text(encoding='utf-8')
l=(r/'app/src/main/java/com/dg/precaldnp/vision/LegacyRimRepro3250.kt').read_text(encoding='utf-8')
e=(r/'app/src/main/java/com/dg/precaldnp/vision/EdgeMapBuilder3250.kt').read_text(encoding='utf-8')
err=[]
def need(ok,msg):
    if not ok: err.append(msg)
need('data class IlluminationNormalizedGray3250' in l,'data class SSR')
need('fun buildIlluminationNormalizedGray3250(' in l,'función SSR')
need('sigmaFraction3250: Double = 0.10' in l,'sigma 0.10')
need('lowPercentile3250: Double = 0.02' in l,'P2')
need('highPercentile3250: Double = 0.98' in l,'P98')
need('kotlin.math.ln(signal3250 + 1.0)' in l,'log señal')
need('kotlin.math.ln(light3250 + 1.0)' in l,'log luz')
need('ILLUM_NORM_SSR3250' in l,'log SSR')
need('DEBUG_DNP_HALF_SSR_MARCO_3250 = true' in p,'flag SSR')
need('grayU83250 = subsampledGrayOdU83250' in p,'HALF OD')
need('grayU83250 = subsampledGrayOiU83250' in p,'HALF OI')
need('debugTag3250 = "OD_HALF_SSR_NORM"' in p,'MARCO OD SSR')
need('debugTag3250 = "OI_HALF_SSR_NORM"' in p,'MARCO OI SSR')
need('halfSsrMarcoHardOd3250' in p and 'halfSsrMarcoHardOi3250' in p,'HARD SSR')
need('halfSsrEdgePolysOd3250' in p and 'halfSsrEdgePolysOi3250' in p,'polys SSR')
need('halfSsrOfficialPolysOd3250' in p and 'halfSsrOfficialPolysOi3250' in p,'periocular SSR')
for n in ['OD_LIGHTMAP_HALF_SSR_3250.png','OI_LIGHTMAP_HALF_SSR_3250.png','OD_GRAY_HALF_SSR_NORM_3250.png','OI_GRAY_HALF_SSR_NORM_3250.png','OD_POLY_HALF_SSR_MARCO_3250.png','OI_POLY_HALF_SSR_MARCO_3250.png']:
    need(p.count(n)==1,n)
need('USE_DNP_HALF_WINNER_MARCO_3250 = true' in p,'autoridad MARCO')
need('authority=DIAGNOSTIC_ONLY' in p,'diagnóstico only')
need('officialAuthority=$officialEdgeInputSource3250' in p,'official authority log')
need('private const val EDGEMAP_STRONG_3250 = 85' in e,'EdgeMap strong')
need('private const val EDGEMAP_WEAK_FLOOR_3250 = 30' in e,'EdgeMap weak')
if err:
    print('FAIL HALF SSR illumination normalization contract:')
    [print(' -',x) for x in err]
    sys.exit(1)
print('PASS HALF SSR illumination normalization contract')
print(' - HALF 0.5 -> SSR gris -> MARCO actual')
print(' - P2..P98, HARD, polys, periocular')
print(' - autoridad oficial intacta')
