from pathlib import Path

BURST = Path('app/src/main/java/com/dg/precaldnp/ui/DnpBurstMeasureOrchestrator3250.kt')
PIPE = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt')

burst = BURST.read_text(encoding='utf-8')
pipe = PIPE.read_text(encoding='utf-8')

checks = {
    'burst captures ImageProxy instead of direct JPEG file output':
        'ImageCapture.OnImageCapturedCallback' in burst,
    'burst persists lossless PNG winner':
        'IMAGE_PROXY_PNG_LOSSLESS' in burst and 'buildTempFilePng3250' in burst,
    'burst no longer feeds DIRECT_TEMP_JPEG to measurement':
        'mode=DIRECT_TEMP_JPEG' not in burst,
    'burst still runs pipeline only once':
        'mode=SINGLE_PIPELINE_RUN' in burst and 'measure3250(selectedShot3250.uri3250)' in burst,
    'ROI authority uses stable per-eye geometry':
        'traceStage3250("build_roi_legacy_geometry")' in pipe,
    'global frame split is no longer ROI authority':
        'traceStage3250("build_roi_from_frame")' not in pipe,
    'legacy ROI width scale restored':
        'widthScale: Float = 1.40f' in pipe,
    'OD ROI uses its real pupil Y':
        'pupil = pm.pupilOdForRoi,' in pipe,
    'OI ROI uses its real pupil Y':
        'pupil = pm.pupilOiForRoi,' in pipe,
    'legacy ROI no longer forces common width':
        'roiWOverride3250 = commonRoiW3250' not in pipe,
    'legacy ROI no longer forces common height':
        'roiHOverride3250 = commonRoiH3250' not in pipe,
    'ROI authority is logged':
        'ROI_AUTHORITY3250 source=LEGACY_MIDLINE_4060' in pipe,
}

failed = [name for name, ok in checks.items() if not ok]
for name, ok in checks.items():
    print(('OK   ' if ok else 'FAIL ') + name)

if failed:
    raise SystemExit('missing capture/ROI contract: ' + ', '.join(failed))
