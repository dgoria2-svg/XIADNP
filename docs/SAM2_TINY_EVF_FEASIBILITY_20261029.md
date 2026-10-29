# SAM2 Tiny / EVF — isolated feasibility experiment (2026-10-29)

## Current status: NOT EXECUTABLE, missing trained Tiny EVF bundle

This branch preserves the existing full EVF-SAM2 Large runtime and optical FACE outputs.
It adds a strict Android-side bundle validator for a future SAM2 Tiny EVF bundle.
**It does not include SAM2 Tiny weights, an ONNX export, nor an end-to-end Tiny implementation.**

## Verified upstream facts
- Meta's SAM2 / SAM2.1 Tiny backbone has 38.9M parameters:
  https://github.com/facebookresearch/sam2
- The EVF-SAM codebase has a `sam_scale == tiny` architecture option:
  https://github.com/hustvl/EVF-SAM
- The published EVF-SAM2 weights listed by its authors use SAM2-Large + BEIT-3-Large.
  A Tiny backbone checkpoint on its own is **not** equivalent to trained EVF-SAM2 Tiny.
- Published alternative: EVF-Effi-SAM-B uses EfficientSAM-T with BEIT-3-Base
  (232M parameters). It is a *different* architecture, not a swappable SAM2 encoder.

## Required before enabling execution
1. Locate or train a full checkpoint with SAM2 Tiny and compatible text-image fusion / decoder.
2. Convert the entire matched model to ONNX; preserve weights, do not quantize.
3. Verify numerical output against original implementation, fixed RGB and `eyeglass` prompt.
4. Supply a separate versioned model directory and manifest with validated SHA-256 hashes.
5. Change runtime dispatch only after weights, input/output signatures and semantic validation pass.
6. Keep Large and Tiny jobs/checkpoints in separate namespaces. Do NOT restore the
   existing `encoder.checkpoint` from Large in Tiny runs.
7. Test on Samsung S20 FE: total latency, peak PSS/RSS, mask quality on transparent rims
   versus eyebrows/eyelids and existing binary EdgeMap. No change to FIL, Z, DNP metrics.

## Runtime safety
`Sam2TinyBundleGate3250.validate()` requires an explicit family, Tiny backbone, prompt,
trained-fusion verification declaration, checkpoint lineage, file sizes and SHA-256 checks.
This is only an integrity/lineage gate: it does not prove trained compatibility by itself.
There is intentionally no automatic fallback to the existing Large decoder or BEIT-3.

## Don't repeat previous work
Existing Large preprocessing and encoder checkpoints remain available only for their
specific original capture and original model. Reusing them in Tiny would be invalid.
