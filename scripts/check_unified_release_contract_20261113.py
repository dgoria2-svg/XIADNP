#!/usr/bin/env python3
"""Contrato verificable de la integración unificada. No sustituye prueba en teléfono."""
from pathlib import Path
import xml.etree.ElementTree as ET
import sys

def text(path):
    return Path(path).read_text(encoding="utf-8")

def require(condition, error):
    if not condition:
        raise AssertionError(error)

def firebase(variant):
    p = Path(f"app/src/{variant}/res/values/firebase_services_3250.xml")
    root = ET.parse(p).getroot()
    strings = {el.attrib.get("name"): el.text for el in root.findall("string")}
    app_id = strings.get("google_app_id") or ""
    require(app_id.startswith("1:") and ":android:" in app_id,
            f"{variant}: google_app_id absent or invalid")
    require(strings.get("project_id") == "precaldnp",
            f"{variant}: wrong Firebase project")
    require(bool(strings.get("google_api_key")), f"{variant}: missing Firebase api key")
    return app_id

def main():
    from subprocess import check_output
    # The build source is the short cleaned pipeline, not the old frozen release.
    short = Path("app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt")
    require(short.exists(), "missing short face pipeline")
    require(len(short.read_text(encoding="utf-8").splitlines()) <= 1400,
            "old long pipeline accidentally restored")
    pdf = text("app/src/main/java/com/dg/precaldnp/ui/share/DnpPdfExporter3250.kt")
    lab = text("app/src/main/java/com/dg/precaldnp/ui/share/DnpLabSinglePagePdf3250.kt")
    require("buildOdOiFromFilTextAsIs3250" in pdf, "PDF no longer reads original FIL")
    require("72f / 25.4f" in pdf, "physical PDF scale removed")
    require("drawFilProjection3250" in lab, "lab PDF no longer uses official FIL projection")
    require("missing_flat_fil_for_1to1_pdf" in lab,
            "lab PDF is permitted to invent a missing physical FIL")
    require("pdf_oma_job_mismatch" in lab, "PDF vs OMA job consistency removed")
    require("invalid_flat_fil_for_1to1_pdf" in pdf and
            "missing_flat_fil_bridge_for_1to1_pdf" in pdf,
            "PDF silently accepts missing or invalid FIL geometry")
    d = firebase("debug")
    p = firebase("release")
    require(d != p, "debug and release Firebase must have distinct app IDs")
    still = text("app/src/main/java/com/dg/precaldnp/ui/StillCaptureActivity.kt")
    params = text("app/src/main/java/com/dg/precaldnp/vision/PrecalDemolensSignedEdge3250.kt")
    require("enableContourEvolution3250 = true" in still,
            "first-capture FIL spline was not enabled for both APK variants")
    require("enableContourEvolution3250: Boolean = false" in params,
            "spline must retain explicit opt-in for noncapture tracing calls")
    require("CONTOUR_EVOLUTION3250" in params and
            "outlineForOma3250" in params,
            "spline audit or OMA output wiring missing")
    plans = text("app/src/main/java/com/dg/precaldnp/ui/PlansActivity3250.kt")
    require("queryProductDetailsAsync" in plans, "Play price query missing")
    require("launchBillingFlow" not in plans, "unverified purchase flow reactivated")
    helper = text("app/src/main/java/com/dg/precaldnp/billing/PlayBilling3250.kt")
    require("launchBillingFlow" not in helper and
            "acknowledgePurchase" not in helper,
            "local Billing helper may charge or ACK without server authorization")
    print("OK: short pipeline, PDF 1:1, OMA coherence, Firebase variants, billing gate, spline debug")
    return 0

if __name__ == "__main__":
    try:
        sys.exit(main())
    except (AssertionError, ValueError, OSError) as exc:
        print("INTEGRATION CONTRACT FAILED:", exc, file=sys.stderr)
        sys.exit(1)
