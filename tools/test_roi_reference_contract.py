from pathlib import Path

p = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt').read_text(encoding='utf-8')
b = Path('app/src/main/java/com/dg/precaldnp/ui/DnpBurstMeasureOrchestrator3250.kt').read_text(encoding='utf-8')
c = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFaceCaptureActivity.kt').read_text(encoding='utf-8')

assert 'private const val ROI_REFERENCE_HEIGHT_SCALE_3250 = 1.13f' in p
assert p.count('heightScale = ROI_REFERENCE_HEIGHT_SCALE_3250') == 2
assert 'ROI_REFERENCE_GEOMETRY3250' in p
assert 'ROI_PER_EYE_FINAL3250' in p
assert 'ROI_COMMON_SIZE3250' not in p
assert 'mode=IMAGE_PROXY_PNG_LOSSLESS' in b
assert 'DIRECT_TEMP_JPEG' not in b
assert 'DNP_BURST_DURATION_MS_3250 = 3000L' in c
assert 'DNP_TORCH_WARMUP_MS_3250 = 250L' in c
print('ROI reference contract OK')
