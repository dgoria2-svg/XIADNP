# WorkMask bridge anchor correction

Goal: initialize the common Precal-to-RGB registration from the observed bridge
midpoint and the existing official ROI midline, never from segmentation bounds.
Architecture: retain RGB evidence, the WorkMask search gate, common anisotropy,
unchanged source FIL placements and inverse metric conversion. WorkMask topology
is a separate question; no face-oval clipping or forced bilateral symmetry here.
Tech stack: existing Kotlin/OpenCV modules; isolated Kotlin compiler harness.
Spec: user's correction in this session; search starts bridge-to-midline and
WorkMask supplies only where to search.

- [x] Reproduce the missing explicit-anchor interface with a small geometry test.
- [x] Pass source nasal-contact midpoint, target midline at existing bridge row
  and pupil-span/source-center-span initial scale to the fitter. This ratio is
  only a guess; it is not a physical pupil/lens-center correspondence.
- [x] Remove the gated edge bounding-box seed. Search several common scales
  inside existing limits; retain all coverage and bridge acceptance gates.
- [x] Log seed provenance, seed matrix and independent-vs-metric scale roles.
- [x] Verify anchor/scale invariance to a synthetic distant edge leak, synthetic
  RGB fit and common anisotropic mirrored inverse. Compile changed modules.
- [ ] Publish only the intended files to the same experiment branch with a lease.

Decision: keep common translation refinement and its existing bounds; the midline
is the initial alignment, not a claim that facial and frame midlines always agree.
Decision: retain GrabCut unchanged while explaining how landmark-based lateral
limits and row continuity differ; do not invent a vertical landmark rim boundary.

Phone validation remains required. This does not establish optical accuracy.
