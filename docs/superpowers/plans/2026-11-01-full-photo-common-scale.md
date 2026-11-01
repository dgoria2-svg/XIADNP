# Full-photo common scale implementation plan

> For agentic workers: implement inline using executing-plans; user authorized proceeding.

**Goal:** compare FACE RGB, WorkMask, Precal front and FIL on one physical crop at a fixed common scale.
**Architecture:** capture-specific full-photo geometry; pure scale conversion; calibrated pupil-centered ROI; fixed-scale pose with diagnostic anisotropy.
**Tech Stack:** existing Kotlin/CameraX/OpenCV; no dependency changes.
**Spec:** docs/superpowers/specs/2026-11-01-full-photo-common-scale-design.md

## Constraints
No hidden fallback; invalid inputs fail explicitly. Physical ROI 180x80 mm, 35/65 vertical split. Native RGB pixel grid. Preserve source placements and manual correction contract. Iris is an explicitly labelled estimated calibration, not true frame depth.

## Review focus
Wrong burst exposure; lost rotation/resize; missing intrinsics; raw-vs-rectified double scaling; automatic bridge/anisotropy overriding baseline; ROI origins and manual edits.

### Task 1: scale and crop
- [ ] Test ratios under differing distance/resolution, rotated focal axes, missing values, and calibrated ROI independent of pupil span.
- [ ] Implement pure full-photo conversion and explicit calibrated ROI builder.
- [ ] Run focused JUnit tests.

### Task 2: integration and comparison
- [ ] Attach actual frontal exposure geometry to prior and selected still geometry to FACE measurement.
- [ ] Use still iris estimate, validate photo dimensions, build calibrated crop before mask/RGB.
- [ ] Fix common scale in fitting; retain anisotropy and bridge changes only as diagnostics.
- [ ] Draw/export comparison at native crop scale; persist inputs/provenance/residuals.
- [ ] Verify focused geometry and existing ROI tests, Kotlin syntax, inspect diff, fresh review, publish only this patch with expected-head lease.

## Validation limits
Full Android build/device capture must be reported if SDK/dependencies are unavailable. Pure geometry tests do not establish camera calibration accuracy.
