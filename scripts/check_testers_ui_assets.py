#!/usr/bin/env python3
"""Validación determinista de las 18 mascotas visuales para la versión testers.

No inspecciona ni modifica ningún archivo de medición.
"""
from pathlib import Path
import re

ROOT = Path(__file__).resolve().parents[1]
ASSETS = ROOT / "app/src/main/res/drawable-nodpi"
HELPER = ROOT / "app/src/main/java/com/dg/precaldnp/ui/MascotWaitingUi3250.kt"
EXPECTED = [f"dnpxia_mascota_{n:02d}.webp" for n in range(1, 19)]


def main() -> None:
    files = sorted(path.name for path in ASSETS.glob("dnpxia_mascota_*.webp"))
    assert files == EXPECTED, f"Assets missing or unexpected: {sorted(set(files) ^ set(EXPECTED))}"
    total = 0
    for name in EXPECTED:
        path = ASSETS / name
        data = path.read_bytes()
        assert data[:4] == b"RIFF" and data[8:12] == b"WEBP", f"Invalid WebP: {name}"
        assert 1000 < len(data) <= 150_000, f"Image not optimized: {name} ({len(data)} bytes)"
        total += len(data)

    references = re.findall(r"R\\.drawable\\.(dnpxia_mascota_\\d{2})", HELPER.read_text(encoding="utf-8"))
    assert references == [x.removesuffix(".webp") for x in EXPECTED], "Mascot references mismatch"
    assert total < 1_500_000, f"Images use too much storage: {total} bytes"
    print(f"Testers assets OK: {len(EXPECTED)} WebP, {total:,} bytes")


if __name__ == "__main__":
    main()
