# WorkMask RGB Precal — implementation plan

Goal: one active FACE path: WorkMask -> RGB evidence -> common Precal registration
-> measurements from that pose. Kotlin/OpenCV; reuse existing RGB Lab rules.

User constraints: disable Tiny and all previous FACE comparison/calculation paths;
keep physical testing on the phone; preserve Precal's metric reference; bridge is
measured in RGB as a consistency check and never assigned its reference value.

- [x] Return the existing workMask data without exporting the old debug panels.
- [x] Gate the existing RGB Di Zenzo + Lab material evidence by workMask; compute
  gradients on unmasked RGB first to avoid inventing an edge at the mask boundary.
- [x] Register the observed Precal front with one translation, rotation and X/Y
  scale; transport both FILs with exactly that transformation. Start isotropic,
  retain anisotropy only if it improves the fit. No per-eye translation or scale.
- [x] Convert coordinates through the inverse transform. Measure the observed
  boxing bridge separately against Precal's reference; do not calibrate with it.
- [x] Enter this path immediately after landmarks/pupil assignment, before old
  ROI, grayscale EdgeMap, projection sweeps, radial variants or ONNX jobs.
- [x] Save only masked RGB input, final match and its JSON/log. Reject insufficient
  RGB coverage; do not fall back to guessed metric output.
- [x] Review pinned diff and compile the new Kotlin modules where feasible.
  Full APK/physical validation remains on the user's phone as requested.

Ruling: keep old implementations in source but bypass them by the active branch
switch, so this experiment is reversible and does not alter Precal capture.
Ruling: bridge expectation is not 'always smaller'; resize must preserve mm,
and a physical projection difference must be evaluated rather than assumed.

Verification: five changed/new standalone modules compiled successfully with
Kotlin 2.0.21, Android 14 API classes and OpenCV 4.13.0 classes. Dependency stubs
cover pipeline carrier types, FIL dimensions and the existing export helper;
Precal prior and metrics declarations came from the pinned repository source.
This is not a full application build, inference test or physical measurement test.
Bridge lookup uses the same observed INNER nasal contacts as the Precal reference;
FIL extrema remain separate diagnostics. The bridge body is held out of pose cost.

Final matching contract: WorkMask gates RGB search only. Registration maximizes
compact positive Precal-to-RGB correspondence support, balanced by sectors;
unmatched fragments exert no distance attraction. Initialization uses gated RGB
width, not WorkMask height. Common X/Y scale is selected by increased RGB support
at the same final tolerance. Bilateral coverage gates and the independent observed
bridge check remain. MATCH shows supported samples magenta and unmatched samples
gray in that initial rendering, without adding exports. Revised modules passed isolated Kotlin compilation;
capture, inference quality and physical measurement testing remain on the phone.

User refinement: residual rotation is per FIL/eye. Keep each Precal placement as
the baseline and check a bounded angular candidate about its fixed source center,
using RGB evidence and unchanged common front pose. Supported candidates update
the source FIL used for metrics; unsupported candidates stay diagnostic only.
Metrics derive directional px/mm from the final RGB pose and use the full inverse,
not a guessed scalar or an additional Z factor. The bridge uses original observed
Precal contacts and the common pose. MATCH now has original-Precal, black RGB
correspondence, and dimmed-RGB/FIL panels; still two PNG exports total.

User output refinement: export independent PRECAL_FIL, RGB_MATCH and FIL_RGB
images plus INPUT_RGB and one IRIS image per available eye. No combined contact
sheet is saved; Results opens FIL_RGB. Preserve matching and acceptance rules.
Expose raw candidate DNP/height/PN/diameter numbers in diagnostic JSON/log, and
DNP/heights in FIL_RGB, with rejected candidates explicitly NOT VALIDATED.
Official metrics keep their existing gates and bridge remains independently observed.
