# Precal prior: rigid pupil-radial diagnostic (2026-10-20)

## Purpose and fixed conditions

Compare the observed Precal front and FIL with the actual DNP bilateral RGB40/85 binary at capture time. The experiment uses `guess / 1.025` as its fixed nominal px/mm. This 2.5% correction is an imposed hypothesis, not a measured depth or fitted scale.

The measured OD/OI pupils define projection reference and radial origins. The older renderer call passed the parser's inferred FIL anchors; this call now passes `pm.pupilOdDet` and `pm.pupilOiDet` after requiring `pm.odOkReal && pm.oiOkReal` (monocular/missing detections skip this bilateral diagnostic) instead.

Existing `filScaleY3250` from Precal is applied once while building the seed FIL. The source front is reflected once from internal to frontal view. Geometry of each placed FIL is then preserved exactly; only Tx, Ty and rotation may change. No result feeds official V9/V10, masks, corridor, scale or reported metrics.

## Fit and observations

- Input is the original in-memory bilateral binary, before anatomical veto/corridor or colored drawing. No screenshot recovery or inferred pixels.
- Each eye uses 800 rays from its measured pupil. The nearest observed binary pixel to each predicted intersection is selected, with lateral distance <=1.25px and radial difference <=6px. The first hit has no priority.
- Coincidence means radial difference <=2px. TOP has weight0.2; other sectors1.0. This proximity does not establish physical rim identity.
- V10-style search: coarse Tx +/-2mm, Ty +/-4mm, rotation +/-6deg; local +/-0.75mm and +/-1deg. The initial candidate is included. A boundary flag identifies a result that reaches the global search envelope.
- The diagnostic is not the complete production V10 solver: it has no independent identified-bottom-polyline authority. Empty or insufficient evidence is explicitly unavailable.

## Saved output

All filenames in one run share a timestamp:

- `Pictures/medirDNP/PRECAL_DNP_BINARY_*.png`: clean original DNP binary, no header or overlays.
- `PRECAL_SOURCE_BINARY_*.png`: clean native Precal front crop, preserving its source px/mm in the audit.
- `PRECAL_PROJECTED_BINARY_GUESS254_*.png`: Precal front mapped into the DNP ROI at the corrected scale, no header.
- `PRECAL_BINARIES_GUESS254_*.png`: white DNP, cyan projected Precal, yellow exact occupied-pixel overlap; nominal initial pose only.
- `PRECAL_RADIAL_BEFORE_*.png` and `PRECAL_RADIAL_AFTER_*.png`: white actual DNP binary, violet expected FIL, green actual occupied pixels whose radial residual <=2px, orange actual occupied pixels whose residual is2..6px. Green/orange are drawn only at integer observed coordinates, never at substituted expected positions. Crosses are measured pupils. Support, transforms and unavailable/boundary status appear in the header.
- `Download/medirDNP/PRECAL_RADIAL_AUDIT_*.json` (API29+): ROI, pupils, source scale, locked scale, prior Y factor, per-eye transform/status, and all800 expected/observed coordinates before and after. Missing observations are null. API24..28 writes JSON under the app's external Documents directory.

The existing `PRECAL_FRONT_GUESS_*.png` remains an uncorrected nominal diagnostic; its title is different from the new corrected experiment. A diagnostic failure is logged and cannot replace the official measurement.

## Verification

Unit tests exercise fixed scale correction, observed-vs-predicted coordinates, later-hit selection, rigid pose recovery with invariant segment lengths, empty binary and malformed input. Full Android unit tests and debug assembly run in the branch workflow.
