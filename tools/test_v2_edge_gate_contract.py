from pathlib import Path

legacy = Path('app/src/main/java/com/dg/precaldnp/vision/LegacyRimRepro3250.kt').read_text(encoding='utf-8')
pipeline = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt').read_text(encoding='utf-8')

checks = {
    'legacy soft mask input': 'softVetoMaskU83250: ByteArray? = null' in legacy,
    'legacy coherence radius': 'V2_COHERENCE_RADIUS_3250 = 2' in legacy,
    'legacy coherence neighbors': 'V2_COHERENCE_MIN_NEIGHBORS_3250 = 2' in legacy,
    'legacy 35 degree orientation': 'V2_ORIENTATION_COS_35_3250 = 0.8191520f' in legacy,
    'legacy strong fine branch': 'val fineStrong3250 =' in legacy,
    'legacy soft blocks weak only': 'softBlockedWeak3250++' in legacy,
    'legacy gate log': 'V2_EDGE_GATE3250' in legacy,
    'raw V2 retained for audit': 'edgeRawBinaryU83250' in legacy,
    'OD soft mask wired': 'softVetoMaskU83250 = edgeAnatomyMasksOd3250.softVetoU83250' in pipeline,
    'OI soft mask wired': 'softVetoMaskU83250 = edgeAnatomyMasksOi3250.softVetoU83250' in pipeline,
    'DNP source names soft coherence': 'DNP_EXPERIMENT_PY_V2_SOFT_COHERENCE_HARD3250' in pipeline,
    'DNP logs gate counts': 'odGateNZ=' in pipeline and 'oiGateNZ=' in pipeline,
}

failed = [name for name, ok in checks.items() if not ok]
for name, ok in checks.items():
    print(('OK   ' if ok else 'FAIL ') + name)

if failed:
    raise SystemExit('missing contract: ' + ', '.join(failed))
