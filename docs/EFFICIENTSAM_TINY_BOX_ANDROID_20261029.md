# EfficientSAM-Ti BOX — Android experiment

This branch runs **EfficientSAM Tiny**, NOT EVF-Effi-SAM-B, NOT EVF-SAM2, and NOT
text prompt `eyeglass`. It uses the current bilateral FACE ROIs as box prompts,
in a separate :evf Android process. Optical metrics / FIL / Z / original EdgeMap
are unchanged. PNG outputs are research evidence only, written in the private
job folder at `/data/user/0/com.dg.precaldnp/files/evf_jobs/capture_*/`.

## Reproducible model pair

Official EfficientSAM split ONNX models, Apache-2.0:
- https://huggingface.co/yunyangx/EfficientSAM/resolve/main/efficientsam_ti_encoder.onnx
- https://huggingface.co/yunyangx/EfficientSAM/resolve/main/efficientsam_ti_decoder.onnx

Upstream contract:
https://github.com/yformer/EfficientSAM/blob/main/EfficientSAM_onnx_example.py
Additional validated wrapper:
https://github.com/vietanhdev/samexporter/blob/main/samexporter/efficient_sam_onnx.py

The ONNX pair should be installed once as:
`/sdcard/Android/data/com.dg.precaldnp/files/efficientsam_tiny/`
with names `efficientsam_ti_encoder.onnx` and `efficientsam_ti_decoder.onnx`.
Android 11+ can restrict file browser access; use adb (Windows PowerShell):

```powershell
$adb = "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe"
mkdir efficient_sam_models -Force
Invoke-WebRequest "https://huggingface.co/yunyangx/EfficientSAM/resolve/main/efficientsam_ti_encoder.onnx" -OutFile efficient_sam_models/efficientsam_ti_encoder.onnx
Invoke-WebRequest "https://huggingface.co/yunyangx/EfficientSAM/resolve/main/efficientsam_ti_decoder.onnx" -OutFile efficient_sam_models/efficientsam_ti_decoder.onnx
& $adb shell mkdir -p /sdcard/Android/data/com.dg.precaldnp/files/efficientsam_tiny
& $adb push efficient_sam_models/efficientsam_ti_encoder.onnx /sdcard/Android/data/com.dg.precaldnp/files/efficientsam_tiny/
& $adb push efficient_sam_models/efficientsam_ti_decoder.onnx /sdcard/Android/data/com.dg.precaldnp/files/efficientsam_tiny/
```

Models are downloaded to a PC only as a transport step, but inference runs entirely
on the Android phone. Previous EVF-Large model imports are NOT used or deleted.

## Runtime contract

- Oriented RGB still, downscaled at most to 1024px max dimension for experimental
  segmentation only. This DOES NOT rescale optical measurements.
- Encoder NCHW float32 `batched_images`, RGB / 255.
- Decoder `image_embeddings`, `batched_point_coords` shape [1,1,2,2],
  `batched_point_labels` [1,1,2] labels 2 and 3 for BOX corners,
  `orig_im_size` int64 [height,width].
- Highest predicted IoU candidate selected. Output `EFFSAM_OD_MASK.png`,
  `EFFSAM_OI_MASK.png` plus `state.json` and source snapshot.
- No automatic promotion to INNER, no change to FIL, DNP, scale, geometry, Z.
- Compare with RGB / translucent rims and reject eyebrow/pupil contamination.

## Experimental limitations
- Not benchmarked yet on Samsung S20 FE; Android/Gradle build not run here.
- Model files are not bundled or fetched by the Android app.
- This pair has **no semantic eyeglasses recognition**. A BOX can select the wrong
  region; only visual evidence can establish whether the rim is captured.
- Each ROI opens decoder separately; potential optimization after correctness.
