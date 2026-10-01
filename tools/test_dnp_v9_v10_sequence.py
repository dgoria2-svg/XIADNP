from pathlib import Path

pipeline = Path("app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt").read_text(encoding="utf-8")
global_fil = Path("app/src/main/java/com/dg/precaldnp/facepipeline/seed/GlobalFilRegistration3250.kt").read_text(encoding="utf-8")

errors = []

if "PolylineTangentCutDiscard3250.cutAndDiscard3250" in pipeline:
    errors.append("tangent-cut experiment is still wired into DNP polylines")

if "input3250 = tangentCutDiscard3250" in pipeline:
    errors.append("structural filter still receives tangent-cut fragments")

if pipeline.count("GlobalFilRegistration3250.solveFromV93250(") != 2:
    errors.append("V10 must be called from V9 exactly once per eye")

if "GlobalFilRegistration3250.solveFromV83250(" in pipeline:
    errors.append("V10 still starts directly from V8")

if "fun solveFromV93250(" not in global_fil:
    errors.append("GlobalFilRegistration3250 has no V9-seeded entry point")

if "v9Fit3250: RadialHoleV9FilFit3250?" not in global_fil:
    errors.append("V10 does not receive the V9 fit explicitly")

if "global_v9_scale_tx_ty_rot_audit" not in global_fil:
    errors.append("V10 result does not identify V9 as its authority seed")

if errors:
    raise SystemExit("\n".join(f"FAIL: {e}" for e in errors))

print("OK: tangent cut removed and V10 is sequenced after V9 for both eyes")
