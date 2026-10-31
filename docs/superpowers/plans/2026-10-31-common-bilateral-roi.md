# Common bilateral ROI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Share the existing FACE bilateral ROI across WorkMask, RGB and Precal comparison.
**Architecture:** Resolve canonical eye ROIs once; pass their pixel-cover union to WorkMatch. Own one cropped bitmap for the complete comparison and retain its global offset for metrics.
**Tech Stack:** Existing Kotlin/Android/OpenCV 4.13. No dependency/version changes.
**Spec:** docs/superpowers/specs/2026-10-31-common-bilateral-roi-design.md

## Global Constraints
- Same source pixels, no resize; P99 computed on the common bilateral crop.
- Preserve Precal source mm, common pose, bridge guard, manual Results and Z behavior.
- Do not reactivate earlier fit paths; retain separate diagnostic files.
- Explicit invalid-ROI failures; crop lifetime must not recycle the original photo.

## Review Focus
- Nonzero crop origin and mirrored/anisotropic pose conversions.
- Edge-clamped canonical ROI and monocular placeholder seeds.
- A full-photo crop sharing the original bitmap: ownership and recycling.
- Same pixel grid/bitmap for GrabCut, gradients, Lab and correspondence drawings.
- Legacy score callers keep the existing wrapper behavior.

### Task 1: Canonical ROI and shared comparison bitmap
**Files:** DnpFacePipeline3250.kt; new WorkMaskRoiInput3250.kt; OpenCvWorkMaskAudit3250.kt; WorkMaskRgbEvidence3250.kt; WorkMaskPrecalMatch3250.kt; DnpRgbHvScoreIdentifier3250.kt; WorkMaskRoiInput3250Test.kt; tools/workmask/README.md.
**Interfaces:** WorkMaskRoiInput3250.crop3250(photo, globalRect), rgb3250, boundsGlobal3250, local3250, global3250, close; WorkMatch.run3250(...,bilateralRoi3250).
- [x] Write checks for exact pixel crop/origin, invalid bounds, full-photo ownership, metric roundtrip and shared input dimensions; observe missing feature failure.
- [x] Resolve existing ROI construction before the active return; union the two pixel-cover ROIs.
- [x] Add shared crop ownership and crop-consuming WorkMask/RGB APIs. Keep existing legacy wrappers.
- [x] Use the same bitmap for comparison diagnostics and export ROI_RGB; audit P99/ROI source.
- [x] Run isolated Kotlin compilation, crop/coordinate checks and source syntax. Full APK/phone capture remains an external verification when the Android build environment is unavailable.
- [x] Review the patch; publish on the authorized experiment branch using the verified base as a head lease. Remote head verification is recorded after the commit is created.

Verification: isolated modules compile; seven-file Kotlin syntax passes. Four checks run against JVM graphics fixtures, including 18 physical inverse roundtrips; full APK/native OpenCV/Robolectric run unavailable locally. Independent review found iris debug references to the old photo; corrected to shared crop/local coordinates, reviewer confirmed no remaining important findings.
