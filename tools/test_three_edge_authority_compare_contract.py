#!/usr/bin/env python3
from pathlib import Path
import sys

ROOT = Path(__file__).resolve().parents[1]
PIPE = ROOT / "app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt"
text = PIPE.read_text(encoding="utf-8")
errors = []

def need(ok, msg):
    if not ok:
        errors.append(msg)

# La autoridad debe volver al EdgeMapBuilder actual, no a un HALF temporal.
need('val officialEdgeInputSource3250 = "EDGE_MAP_ACTUAL"' in text,
     "la fuente oficial no declara EDGE_MAP_ACTUAL")
need('val officialEdgeInputOdU83250 = edgePackOd3250.detectorInputU83250' in text,
     "OD no usa detectorInput del EdgeMap actual como autoridad")
need('val officialEdgeInputOiU83250 = edgePackOi3250.detectorInputU83250' in text,
     "OI no usa detectorInput del EdgeMap actual como autoridad")
need('USE_DNP_HALF_WINNER_DIRECT_3250' not in text,
     "sigue existiendo el override HALF_DIRECT")
need('USE_DNP_HALF_WINNER_MARCO_3250' not in text,
     "sigue existiendo el override HALF_MARCO")

# El comparativo visual debe tener exactamente los tres caminos pedidos.
need('DEBUG_DNP_THREE_EDGE_COMPARE_3250 = true' in text,
     "comparativo de tres caminos no está activo")
for name in (
    'OD_POLY_HALF_MARCO_3250.png',
    'OI_POLY_HALF_MARCO_3250.png',
    'OD_POLY_HALF_OLD_3250.png',
    'OI_POLY_HALF_OLD_3250.png',
    'OD_POLY_EDGE_MAP_ACTUAL_3250.png',
    'OI_POLY_EDGE_MAP_ACTUAL_3250.png',
):
    need(f'"{name}"' in text, f"falta dump {name}")

need('POLY_HALF_DIRECT_3250.png' not in text,
     "HALF_DIRECT sigue en el comparativo")
need('DEBUG_DNP_DIRECT_MARCO_COMPARE_3250' not in text,
     "sigue el bloque DIRECT/MARCO viejo")
need('DEBUG_DNP_HALF_WINNER_DIRECT_3250' not in text,
     "sigue debug HALF_DIRECT viejo")
need('DEBUG_DNP_HALF_WINNER_MARCO_3250' not in text,
     "sigue debug HALF_MARCO redundante")

# Logs: composición y aporte diferencial contra la autoridad.
need('EDGE_COMPARE3250[' in text,
     "faltan logs de composición por constructor")
need('EDGE_COMPARE_DELTA3250[' in text,
     "faltan logs de aporte diferencial contra EdgeMap actual")
need('candidateOnlyNZ=' in text and 'authorityOnlyNZ=' in text and 'sharedNZ=' in text,
     "faltan métricas de solapamiento/aporte")
need(text.count('authority3250 = true') >= 2,
     "EDGE_MAP_ACTUAL no está marcado como autoridad en OD/OI")
need(text.count('authority3250 = false') >= 4,
     "HALF_MARCO/HALF_OLD no están marcados como candidatos en OD/OI")

# HALF OLD debe seguir aislado; Precal/EdgeMapBuilder no puede consumir score HALF.
HALF = ROOT / "app/src/main/java/com/dg/precaldnp/vision/DnpHalfOldEdgeMap3250.kt"
EDGE = ROOT / "app/src/main/java/com/dg/precaldnp/vision/EdgeMapBuilder3250.kt"
half = HALF.read_text(encoding="utf-8")
edge = EDGE.read_text(encoding="utf-8")
need('DnpCardinalScore3250.build3250(' in half,
     "HALF_OLD perdió score cardinal")
need('DnpCardinalScore3250' not in edge,
     "EdgeMapBuilder/Precal volvió a contaminarse con score HALF")

if errors:
    print("FAIL three-edge authority compare contract:")
    for e in errors:
        print(" -", e)
    sys.exit(1)

print("PASS three-edge authority compare contract")
print(" - HALF_MARCO candidato")
print(" - HALF_OLD candidato")
print(" - EDGE_MAP_ACTUAL autoridad")
print(" - HALF_DIRECT fuera")
print(" - logs de composición y delta presentes")
