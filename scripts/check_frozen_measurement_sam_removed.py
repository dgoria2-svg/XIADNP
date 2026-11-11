#!/usr/bin/env python3
"""Cierre testers: la ÚNICA diferencia permitida en DnpFacePipeline3250
es quitar los dos bloques laterales de SAM/EVF. La medición debe ser idéntica.
"""
from pathlib import Path
import subprocess

ROOT = Path(__file__).resolve().parents[1]
BASE = "origin/release/congelado-produccion-20261110"
PATH = "app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt"

def exact_cut(text: str, before: str, after: str, guard: tuple[str, ...]) -> str:
    a = text.find(before)
    b = text.find(after, a)
    assert a >= 0 and b > a, f"Falta un delimitador SAM: {before[:60]}"
    removed = text[a:b]
    assert all(token in removed for token in guard), "El tramo no coincide con el circuito SAM"
    return text[:a] + text[b:]

def main() -> None:
    base = subprocess.check_output(["git", "show", f"{BASE}:{PATH}"], cwd=ROOT).decode("utf-8")
    expected = exact_cut(
        base,
        "        // Active experiment: full EVF-SAM2 on THIS still",
        "        // NUEVO CIRCUITO FACE DIRECTO:",
        ("val evfRois3250", "Do not run the large ONNX models"),
    )
    expected = exact_cut(
        expected,
        "        // Commit current RGB still and ROIs before handing off to the isolated :evf process.",
        "        return MeasureOut3250(",
        ("ctx.startService(intent)", "evf_jobs", "EvfSam2WorkerService3250"),
    )
    actual = (ROOT / PATH).read_text(encoding="utf-8")
    assert actual == expected, (
        "DnpFacePipeline3250 difiere del congelado más allá de quitar los sidecars SAM. "
        "No modificar resultados, escalas, pose ni medición."
    )
    assert "EvfSam2WorkerService3250" not in actual
    print("Medición congelada: archivo idéntico salvo eliminación EXACTA de 2 bloques SAM/EVF.")

if __name__ == "__main__":
    main()
