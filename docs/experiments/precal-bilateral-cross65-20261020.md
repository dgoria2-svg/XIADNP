# Cross65 whole-front experiment — 2026-10-20

## Approved behavior

The printed crosses establish two known coordinates in the sheet, 65mm apart. They are not pupil detections or mandated lens centers. Rectification comes from the four existing markers, with150mm spacing. The bundled A4 preserves the100mm central circle and check bar, restores20/14mm side circles, and includes the180x80mm frame rectangle at x15..195/y190..270mm. Crosses are x72.5/137.5,y230mm; their arms are14mm. The central circle is centered between the markers. The position icon stays below the frame ROI.

The official Demolens/FIL metric pipeline still uses its existing circle authority. This diagnostic's frontal reference scale is the rectified cross distance /65, retained separately from the circle/trace px/mm in its JSON. Projection locks target scale to guess/1.025, aligns reference midpoint/roll with measured pupil midpoint/roll, and reflects internal->frontal once. It does not snap each reference independently to a pupil or re-fit scale.

## Source capture

- Extended work canvas reaches the bottom of the new rectangle; interior front crop is x20..190/y191.5..268.5mm.
- Preserve original source binary and source-footprint exclusion. Veto only the known cross strokes with0.6mm+3px halo, retaining a separate excluded mask. No inpainting or morphological completion.
- Existing source FIL matches guide800 radial rays from each paper cross. All occupied candidates are retained. Closed-chain selection uses candidates within1.2mm of the source FIL guide and residual continuity, with explicit null missing rays. It is not independent proof of physical inner-rim identity.
- Normalized coordinates use the cross midpoint, horizontal cross axis, and cross-derived reference scale. No re-centering of individual apertures.
- Keep the complete clean binary for display. A separate fitting mask keeps actual observed source pixels within a symmetric +/-4mm radial envelope and frontal bounds, plus the bridge; source temples/interior dirt are reduced only in this fitting subset. It is not a5mm target-face search corridor. Both masks are exported.

## Whole-front registration

The fit consumes both source rim regions and bridge simultaneously. One Tx, Ty and rotation applies to every source pixel; inter-rim distances and bridge geometry remain invariant. No per-eye DNP fit, scaling, shear, anisotropy or Y compensation is applied to the observed binary. Existing FIL/Y corrections remain in the official pipeline and auxiliary legacy FIL overlay only.

Target evidence is the original DNP bilateral RGB40/85 binary before anatomical veto/corridor, with two measured pupils required by the existing call site. Exact Euclidean nearest occupied-pixel labels support a balanced source-to-target objective: OD and OI each0.45, bridge0.10 when present; upper source rim pixels have weight0.2. Samples are spatially deduplicated and capped at500 per rim /200 bridge. Coarse translation +/-4mmX,+/-8mmY, angle+/-20deg; refinement+/-0.75mm,+/-2deg. Search-envelope contact is flagged.

Available means at least8 observed target contacts within6px in each rim region. It is diagnostic availability, not physical validation or measurement authority. Support is the fraction of sampled source points within2px Euclidean target distance, not the old radial-ray support and not a validated fraction of the rim. Missing targets remain null. Green/orange are painted only at actual occupied DNP integer pixel coordinates, never at predicted coordinates.

## Outputs

At `Pictures/medirDNP`, a new Precal followed by DNP produces matching timestamps:

- PRECAL_SOURCE_RAW_BINARY: original source crop.
- PRECAL_SOURCE_EXCLUDED: known cross/footprint veto.
- PRECAL_SOURCE_CROSS_VETO_BINARY: complete cleaned source binary, including observed structures outside the fitting subset.
- PRECAL_SOURCE_FIT_MASK: actual source subset used by the joint fit.
- PRECAL_SOURCE_RADIAL: source rays' selected actual pixels plus nominal reference origins; no interpolated points.
- PRECAL_DNP_BINARY: clean target input.
- PRECAL_BILATERAL_PROJECTED_BEFORE / AFTER: clean full-source binary projected using the one global pose.
- PRECAL_BILATERAL_BEFORE / AFTER: white target, cyan full source, yellow exact overlap, green actual target contacts <=2px, orange2..6px. Header reports ONE transform, OD/OI/bridge supports, cost, availability and boundary flag.

At `Download/medirDNP` (API29+): PRECAL_SOURCE_RADIAL JSON retains all800 candidates/selected/nulls per source side and raw/excluded/clean URIs, reference scale and official trace scale; PRECAL_BILATERAL_AUDIT JSON retains one pose and all before/after target contacts. Older APIs use app external Documents. Source cache URIs are provenance within the capture session; accompanying exported PNGs are the portable evidence.

The legacy PRECAL_FRONT_GUESS control remains a nominal uncorrected guess overlay. Use the new BILATERAL files to judge this experiment. Old per-eye PRECAL_RADIAL_BEFORE/AFTER files are no longer generated by the active diagnostic.

## Verification and review

21 focused JVM tests pass, including source veto/raw preservation, multihit selection, missing/unknown rays, both observed rim edges,65mm projection reference, single-pose bilateral/bridge recovery, invariant inter-rim lengths, conflicting independent eye motions, empty targets and actual occupied target coordinates. Changed renderer components compile against actual Android APIs; changed capture/archive compile against actual Android/OpenCV4.13 APIs with unchanged external dependencies stubbed by signature. Full project unit tests/debug assembly run in branch CI.

Independent review found cross-reference/circle-scale mixing and asymmetric source rim extraction. Both were reproduced by failing regressions, fixed, and the full focused suite passed. No official V9/V10 metrics/selection authority is modified.
