# Pupil search ROI Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Crop the active comparison from pupil positions/Guess with an explicit 180 x 80 nominal-mm window.
**Architecture:** A pure Kotlin policy returns integer bounds, requested dimensions, Guess and clipping. FACE passes the layout to WorkMatch, which crops before processing and audits the same policy.
**Tech Stack:** Existing Kotlin/Android/OpenCV; no dependency/model changes.
**Spec:** docs/superpowers/specs/2026-11-01-pupil-search-roi-design.md

## Global Constraints
- Width 180, height 80 nominal mm; 35% above/65% below pupil midpoint Y.
- Guess = horizontal pupil span / 65; no clamp/fallback, HBOX/VBOX or extra width reduction.
- Original pixel grid and axis orientation; clip at image borders without shifting window.
- Preserve monocular search seeds, actual pupil flags, physical metrics and common comparison bitmap.

## Review Focus
- Near borders: actual bounds are intersection, not a translated full-size crop.
- Very small/large capture scale: no hidden Guess floor/ceiling.
- Swapped eye labels and unequal pupil Y: same midpoint rectangle.
- Monocular mirrored seed remains search-only; no metric pupil is fabricated.
- Requested height rounding differs by less than one source pixel, no image resizing.

### Task 1: Policy and active integration
**Files:** new PupilSearchRoi3250.kt, PupilSearchRoi3250Test.kt; modify DnpFacePipeline3250.kt, WorkMaskPrecalMatch3250.kt, tools/workmask/README.md.
**Interface:** PupilSearchRoi3250.build3250(width,height,odX,odY,oiX,oiY) returns Layout3250 with local crop/global bounds and audit metadata.
- [x] Write tests: 900x400 at Guess5; 140px above/260px below; scales below3 and above12; swapped/tilted pupils; clipping without shifting; invalid seed failure.
- [x] Observe missing-policy failure; implement the pure policy.
- [x] Replace active legacy ROI builder with pupil policy and pass layout to WorkMatch; update ROI audit metadata.
- [x] Compile/run policy tests and syntax/interface checks; review diff with a fresh reviewer. Full APK/native capture unavailable locally.
- [x] Publish minimal patch on authorized experiment branch with expected-head lease; remote-head result is recorded in the execution ledger after publication.

Verification: five actual JUnit4 tests PASS; four-file Kotlin syntax PASS; source wiring confirms no legacy ROI builder/FIL dimensions in the active ROI and crop before WorkMask/RGB. Fresh review: no important findings. APK/native capture not run locally. User approved the shown 180x80,35/65 simulation and resumed publication with “Aplica”.
