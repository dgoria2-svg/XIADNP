from pathlib import Path

root = Path(__file__).resolve().parents[1]
vision = root / "app/src/main/java/com/dg/precaldnp/vision"
pipeline = root / "app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt"

precal = (vision / "PrecalEdgeMapTest3250.kt").read_text(encoding="utf-8")
official = (vision / "EdgeMapBuilder3250.kt").read_text(encoding="utf-8")
half_path = vision / "DnpHalfOldEdgeMap3250.kt"
pipeline_text = pipeline.read_text(encoding="utf-8")

assert "EdgeMapBuilder3250" in precal, "Precal debe seguir usando EdgeMapBuilder3250"
assert "DnpHalfOldEdgeMap3250" not in precal, "Precal no debe depender del HALF experimental"

assert "DnpCardinalScore3250" not in official, "EdgeMapBuilder oficial/Precal no debe consumir el score cardinal HALF"
assert "EDGEMAP_MAG_CAP_PCTL_3250" in official, "EdgeMapBuilder oficial debe conservar normalizacion de magnitud P99.8"

assert half_path.exists(), "Debe existir DnpHalfOldEdgeMap3250 aislado"
half = half_path.read_text(encoding="utf-8")
assert "object DnpHalfOldEdgeMap3250" in half
assert "DnpCardinalScore3250.build3250" in half, "HALF_OLD debe consumir el score cardinal comun"
assert "EDGEMAP_COHERENCE_RADIUS_3250" in half, "HALF_OLD debe conservar coherencia"
assert "RECONSTRUCCIÓN ORIENTADA" in half or "RECONSTRUCCION ORIENTADA" in half, "HALF_OLD debe conservar propagacion/reconstruccion"

assert "DnpHalfOldEdgeMap3250.RoiEdgePack3250" in pipeline_text, "Pipeline HALF_OLD debe tipar contra el builder aislado"
assert "DnpHalfOldEdgeMap3250.buildRoiEdgePackFromBitmap3250" in pipeline_text, "Pipeline HALF_OLD debe llamar al builder aislado"

print("PASS Precal/HALF EdgeMap separation contract")
