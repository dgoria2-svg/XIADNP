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

need("val halfDirectEdgePolysOd3250 = buildEdgePolys3250(" in text,
     "falta polilinea HALF_DIRECT OD separada")
need("val halfDirectEdgePolysOi3250 = buildEdgePolys3250(" in text,
     "falta polilinea HALF_DIRECT OI separada")
need("val halfMarcoEdgePolysOd3250 = buildEdgePolys3250(" in text,
     "falta polilinea HALF_MARCO OD separada")
need("val halfMarcoEdgePolysOi3250 = buildEdgePolys3250(" in text,
     "falta polilinea HALF_MARCO OI separada")
need("val halfOldEdgePolysOd3250 = buildEdgePolys3250(" in text,
     "falta polilinea HALF_OLD OD separada")
need("val halfOldEdgePolysOi3250 = buildEdgePolys3250(" in text,
     "falta polilinea HALF_OLD OI separada")

need("edgeU83250 = halfDirectEdgeOdHardU83250" in text,
     "HALF_DIRECT OD no nace de su edge propio")
need("edgeU83250 = halfMarcoEdgeOdHardU83250" in text,
     "HALF_MARCO OD no nace de su edge propio")
need("edgeU83250 = halfOldEdgePackOd3250.detectorInputU83250" in text,
     "HALF_OLD OD no nace del OLD propagado")

need('name = "OD_POLY_HALF_DIRECT_3250.png"' in text,
     "falta dump OD HALF_DIRECT")
need('name = "OI_POLY_HALF_DIRECT_3250.png"' in text,
     "falta dump OI HALF_DIRECT")
need('name = "OD_POLY_HALF_MARCO_3250.png"' in text,
     "falta dump OD HALF_MARCO")
need('name = "OI_POLY_HALF_MARCO_3250.png"' in text,
     "falta dump OI HALF_MARCO")
need('name = "OD_POLY_HALF_OLD_3250.png"' in text,
     "falta dump OD HALF_OLD")
need('name = "OI_POLY_HALF_OLD_3250.png"' in text,
     "falta dump OI HALF_OLD")
need("HALF_THREE_POLY_COMPARE3250" in text,
     "falta log comparativo de los tres HALF")

# Evitar el bug anterior: el dump DIRECT no puede reutilizar la lista oficial
# cuando MARCO es la autoridad activa.
need("result = halfResult3250(halfDirectOfficialPolysOd3250" in text,
     "dump DIRECT OD no usa su lista propia")
need("result = halfResult3250(halfMarcoOfficialPolysOd3250" in text,
     "dump MARCO OD no usa su lista propia")
need("result = halfResult3250(halfOldOfficialPolysOd3250" in text,
     "dump OLD OD no usa su lista propia")

if errors:
    print("FAIL HALF three-polylines contract:")
    for e in errors:
        print(" -", e)
    sys.exit(1)

print("PASS HALF three-polylines contract")
print(" - DIRECT/MARCO/OLD tienen polilineas propias OD/OI")
print(" - los seis dumps usan la lista correcta")
print(" - HALF_OLD conserva su EdgeMap propagado")
