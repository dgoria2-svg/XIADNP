#!/usr/bin/env python3
"""Bloqueo de regresión: el pipeline facial limpio es la autoridad de integración."""
from hashlib import sha1
from pathlib import Path
import sys

PATH = Path("app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt")
EXPECTED_GIT_BLOB_SHA = "b2295579c5a74fcc80aa02d8ab587a834d293f61"
EXPECTED_LINES = 1321

def main() -> int:
    if not PATH.exists():
        print(f"ERROR: falta {PATH}")
        return 1
    content = PATH.read_bytes()
    actual_sha = sha1(f"blob {len(content)}".encode("ascii") + bytes([0]) + content).hexdigest()
    # Explicit Git blob header avoids invoking Git or depending on checkout state.
    # Incluir la linea vacia final, igual que el conteo de GitHub para esta version.
    lines = len(content.split(bytes([10])))
    if actual_sha != EXPECTED_GIT_BLOB_SHA or lines != EXPECTED_LINES:
        print(f"ERROR: pipeline facial limpio alterado: SHA={actual_sha} LINEAS={lines}")
        print(f"Esperado: SHA={EXPECTED_GIT_BLOB_SHA} LINEAS={EXPECTED_LINES}")
        print("No importar el DnpFacePipeline3250.kt de las ramas release antiguas.")
        return 1
    print(f"OK: pipeline limpio preservado: {lines} lineas, blob {actual_sha}")
    return 0

if __name__ == "__main__":
    sys.exit(main())
