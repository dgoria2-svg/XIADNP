# Raw bridge and monocular authority Implementation Plan

> **For agentic workers:** Use superpowers:executing-plans to implement this plan task-by-task.

**Goal:** Evaluate the raw bridge with V8/V9 scales and keep mirrored geometry exclusively in the bridge calculation.

**Architecture:** V10OutputSelection returns independent ocular-metric and bridge fits. DnpFaceMetrics consumes those separately; the manual BOX preserves the synthetic status until actual evidence is available. Remove the inset inputs from live calculations and persisted manual sessions.

**Tech Stack:** Kotlin, Android, JUnit 4, Robolectric, Gradle.

**Spec:** docs/superpowers/specs/2026-10-25-raw-bridge-authority-design.md

## Global Constraints

- No new measurement thresholds or anatomical reference choices.
- No change to existing XY reflection mathematics or Z formulas in this scoped change.
- No mirrored ocular metrics; bridge-only output carries explicit provenance.
- Raw bridge uses the incoming per-eye scale without HBOX/inset compensation.
- Preserve BINOC, MONO_OD, MONO_OI and NO_PUPIL distinctions in the metrics calculator; do not claim the upstream composition gate is fixed.

## Review Focus

- The independent upstream two-real-pupil gate remains unresolved and must be disclosed.
- V10 availability still lacks the final evidence gate; do not claim evidence solidity established.
- Old manual snapshots containing 0.50 must no longer reintroduce the compensation.
- An invalid V9 drawing seed must not become bridge authority.
- A manual adjustment of a synthetic eye must not silently manufacture observed evidence.

### Task 1: Raw bridge

Files: DnpFaceMetrics3250.kt, DnpFacePipeline3250.kt, DnpFaceCaptureActivity.kt, ManualBoxSession3250.kt, ManualBoxActivity3250.kt; test RawBridgeAuthority3250Test.kt.

- [x] Add a rectangle fixture with 80 px gap and 5 px/mm; expect 16 mm without correction, both with pupils and without pupils.
- [x] Run the test against the current implementation and observe failure due to the inset scale factor.
- [x] Remove inset/HBOX correction from bridge calculation and all live callers, including old manual snapshot handling.
- [x] Run the regression and existing tests.

### Task 2: Bridge-only reflection

Files: V10OutputSelection3250.kt, DnpFaceMetrics3250.kt, DnpFacePipeline3250.kt, ManualBoxSession3250.kt, ResultsActivity.kt, MeasurementResults.kt; test RawBridgeAuthority3250Test.kt.

Interfaces: Output3250 adds bridgeFit3250. computeMetrics3250/computeMetricsFromDimensions3250 accept bridgeFit3250 defaulting to fit. Ocular metrics use only the metric fit; bridge uses only the bridge fit.

- [x] Test one valid eye plus one failed eye: valid-eye metrics remain finite, reflected-eye DNP/PN/height/diameter are NaN, bridge is finite and marked as estimated from reflection.
- [x] Test both failures: neither V9 drawing seed produces a bridge.
- [x] Test both real geometries without pupils: bridge remains available, all ocular metrics are unavailable.
- [x] Test invalid/synthetic status remains ineligible after an unrelated manual-eye adjustment.
- [x] Implement independent fits and provenance propagation, preserving existing reflection math.
- [x] Compile Android code and run the complete unit suite.

### Completion

- [x] Review the diff independently, verify no new thresholds or references.
- [x] Publish only the reviewed changes on the existing experiment branch, preserving its real remote parent.
- [x] Report the exact remaining upstream and Z limitations; do not describe this scoped change as completion of the full experiment.


## Execution evidence and remaining scope

- RED: 85 tests, seven intended new failures, zero errors; bridge fixture expected16.0 but received15.619047619047619. All78 pre-existing tests passed.
- GREEN: 85/85 after separating authority and removing inset.
- Additional RED: incoming scale25 px/mm was clamped to20; raw gap expected3.2 but received4.0. The raw bridge now validates positivity/finite units without clamping.
- Expanded GREEN: 89/89 including monocular OD/OI, old snapshot over=0.5, preserved raw value under2Z, and manual bridge-only status.
- Independent final review found an Important propagation gap: PDF/OMA still exported2Z under the bridge name. Two export regressions failed first (DBL expected16.00, actual14.55; missing raw silently replaced).
- Fix pass: raw bridge is used in Results, summary text, PDF table/projection and OMA DBL/MPD. PDF explicitly retains2Z comparison/source; OMA filename marks RAW_XY_ESTIMATE without inventing OMA labels. Complete suite91/91, zero failures/errors/skipped.
- Renderer no longer draws ocular height measurements for unavailable metrics or a bridge marker when raw bridge is absent.

Ruling: the explicitly requested raw bridge is the shared DBL. An XY-derived OMA qualifies its filename, preserving the existing OMA field schema. Cost: renaming that file can discard the provenance qualification.

This scoped change does not resolve the upstream requirement for two real pupils, the independent RGB#11 evidence path, V10 final acceptance thresholds, the legacy Z=1 unavailable-depth behavior, the three-variant metric evaluation UI, or a physically validated front–eye estimate in mm. No new geometry reference or threshold was chosen. No end-to-end monocular capture, physical measurement, APK or full experiment completion is claimed.


Visual QA: Robolectric4.13 does not provide a working native PdfDocument emitter (native document handle0). This was a validation-environment failure, not a measurement correction. The exact private drawPage3250 function was rendered onto a native Android Bitmap with compiled app resources and inspected: raw16.00mm,2Z14.55mm, XY-only provenance and unavailable OI metrics are legible without overlap. Actual PDF serialization remains a device check. This temporary fixture/infrastructure is outside the published repository changes.
