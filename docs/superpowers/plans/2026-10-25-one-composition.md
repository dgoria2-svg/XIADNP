# One composition Implementation Plan

> **For agentic workers:** Use superpowers:executing-plans to implement this plan inline.

**Goal:** V8/V9/V10 and manual BOX consume a single observed Precal–RGB composition; no independent RGB#11 substitution.

**Architecture:** Keep existing official per-ROI polylines; make V10 accept polylines only; require composition before extraction. Reuse its existing binary crop for the manual session and record the source in schema2.

**Tech Stack:** Kotlin/Android, JUnit4, Robolectric, Gradle.

**Spec:** docs/superpowers/specs/2026-10-25-one-composition-design.md

## Global Constraints

- One extraction per eye ROI from the shared registered composition, reused by V8/V9/V10.
- No new measurement thresholds, scales, search bounds, Z formulas or reflection geometry.
- Reject missing composition; no legacy extractor or alternate V10 binary input.
- Manual session identifies the composed source and rejects unknown/old source explicitly.

## Review Focus

- Every official and V8-seed-shadow V10 call must use the same official list.
- A structurally valid empty/competing binary must not override good official polylines.
- Missing composition must not invoke a legacy extractor.
- Manual cropping preserves the exact selected pixels and coordinate origin.
- Old stored RGB#11 sessions must not reenter the new path.

### Task 1: Regression evidence

- [x] Add a V10 fixture with a matching observed circle and a competing empty binary. Expect the official polylines to support the fit; observe old V10 incorrectly rejects it.
- [x] Add missing-composition rejection test; observe old legacy callback silently succeeds.
- [x] Add old manual-source rejection test; observe old reader accepts it.
- [x] Run the focused tests and record actual failures.

### Task 2: Remove alternate authorities

Files: GlobalFilRegistration3250.kt, DnpFacePipeline3250.kt, PrecalGuidedPolyline3250.kt, V10OutputSelection3250.kt, ManualBoxSession3250.kt, ManualBoxActivity3250.kt, default/en strings and regression tests.

- [x] Remove optional V10 binary parameters, selection branch and binary-only helpers. Migrate its behavioral regression to the polylines-only interface; the competing binary can no longer be passed.
- [x] Delete active RGB#11 corridor construction; feed all V10 calls the existing official polylines. Give manual BOX exactly the existing official composition crop.
- [x] Remove the inherited extraction callback and its now-unreachable construction. Require composition/pose before one extraction and preserve point provenance.
- [x] Rename active source labels/edge storage; manual schema2 declares composition source and rejects old/unknown sources with a visible notice.
- [x] Run compile and full suite; check no active RGB#11 builder calls or alternate binary arguments remain.

### Task 3: Review and publish

- [x] Fresh read-only review of this diff, fix material findings through regression tests.
- [x] Compare remote blobs to the validated files; publish on the existing experiment with real parent c2b6265 and lease-checked ref update.
- [x] Report exact scope and remaining monocular/physical acceptance/Z limits.


## Verification and review

- RED on the parent implementation: matching official polylines were overridden by an empty alternate binary; missing composition invoked the legacy callback; a stored schema1 RGB11 session was accepted. Three intended failures observed, no infrastructure errors.
- The V10 regression was migrated to the new polylines-only signature after removing the binary arguments. An alternate binary can no longer be supplied to that API. The matching circle provides over700 observed ray supports and keeps its140px diameter at5px/mm.
- GREEN: :app:compileDebugKotlin :app:testDebugUnitTest completed successfully;97 tests,0 failures,0 errors,0 skipped.
- Fresh read-only review found no material issues or deferred minors. Confirmed official lists feed V8/V9 and all four V10 calls; manual composition crop preserves pixels/origin and old/unknown sources reject explicitly.
- Source-path audit: one extractAll3250 call site used once per ROI; no active pipeline buildAndDumpV9Corridor3250 call, no optional V10 binary parameter/helper, no legacy extraction callback or RGB11 output-authority label.
- Existing scale/search/acceptance/Z/reflection parameters and the raw-bridge calculation were retained. This is a change of evidence authority, not a new physical validation claim.

Ruling: stored manual sessions without the new composition provenance are rejected instead of being migrated or reconstructed. Cost: sessions from the earlier RGB11 path require a fresh capture; the screen explains this explicitly.

Remaining original-experiment work: two-real-pupil registration gate, final physical acceptance criteria and validation of Z/front–eye millimetres. These were not silently resolved here. The historical detector audit utility remains dormant; this change removes its calls and dependency from the active face pipeline.
