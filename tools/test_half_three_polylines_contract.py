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

# Los tres comparadores deben quedar activos en esta rama de auditoría.
need("private const val DEBUG_DNP_DIRECT_MARCO_COMPARE_3250 = true" in text,
     "comparador HALF DIRECT/MARCO no está siempre activo")
need("private const val DEBUG_DNP_HALF_OLD_EDGEMAP_COMPARE_3250 = true" in text,
     "comparador HALF OLD no está siempre activo")

# DIRECT/MARCO deben reutilizar exactamente el resultado ya calculado sobre
# subsampledGray, no volver al gray full ni recalcular otra fuente.
need("val directMarcoOd3250 = halfDirectMarcoOd3250" in text,
     "DIRECT/MARCO OD no reutiliza HALF común")
need("val directMarcoOi3250 = halfDirectMarcoOi3250" in text,
     "DIRECT/MARCO OI no reutiliza HALF común")

# Cada camino construye su propia polilínea y luego pasa por el mismo filtro.
need("val directEdgePolysOd3250 = buildEdgePolys3250(" in text,
     "falta polilínea HALF_DIRECT OD separada")
need("val directEdgePolysOi3250 = buildEdgePolys3250(" in text,
     "falta polilínea HALF_DIRECT OI separada")
need("val marcoEdgePolysOd3250 = buildEdgePolys3250(" in text,
     "falta polilínea HALF_MARCO OD separada")
need("val marcoEdgePolysOi3250 = buildEdgePolys3250(" in text,
     "falta polilínea HALF_MARCO OI separada")
need("val halfOldEdgePolysOd3250 = buildEdgePolys3250(" in text,
     "falta polilínea HALF_OLD OD separada")
need("val halfOldEdgePolysOi3250 = buildEdgePolys3250(" in text,
     "falta polilínea HALF_OLD OI separada")

# Dumps inequívocos: seis PNG de polilíneas, dos por método.
need('"OD_POLY_HALF_DIRECT_3250.png"' in text,
     "falta dump OD HALF_DIRECT")
need('"OI_POLY_HALF_DIRECT_3250.png"' in text,
     "falta dump OI HALF_DIRECT")
need('"OD_POLY_HALF_MARCO_3250.png"' in text,
     "falta dump OD HALF_MARCO")
need('"OI_POLY_HALF_MARCO_3250.png"' in text,
     "falta dump OI HALF_MARCO")
need('"OD_POLY_HALF_OLD_3250.png"' in text,
     "falta dump OD HALF_OLD")
need('"OI_POLY_HALF_OLD_3250.png"' in text,
     "falta dump OI HALF_OLD")

need("HALF_THREE_POLY_COMPARE3250" in text,
     "falta log comparativo de los tres HALF")
need("edgeMapBuilderModified=false halfOldBuilderIsolated=true" in text,
     "HALF_OLD no declara aislamiento del EdgeMapBuilder oficial")

# Evitar el bug anterior: DIRECT no puede dibujar officialEdgePolys (MARCO).
direct_block = text.split("if (DEBUG_DNP_DIRECT_MARCO_COMPARE_3250)", 1)[-1]
direct_block = direct_block.split("val preSeedPupilOdLocal3250", 1)[0]
need("officialEdgePolysOd3250" not in direct_block,
     "comparador DIRECT/MARCO reutiliza la lista oficial en vez de su lista propia")

if errors:
    print("FAIL HALF three-polylines contract:")
    for e in errors:
        print(" -", e)
    sys.exit(1)

print("PASS HALF three-polylines contract")
print(" - DIRECT/MARCO reutilizan el mismo HALF calculado")
print(" - DIRECT/MARCO/OLD tienen polilíneas propias OD/OI")
print(" - los seis dumps están inequívocamente nombrados")
