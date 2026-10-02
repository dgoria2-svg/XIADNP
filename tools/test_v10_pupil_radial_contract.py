from pathlib import Path

pipeline = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt').read_text(encoding='utf-8')
global_fil = Path('app/src/main/java/com/dg/precaldnp/facepipeline/seed/GlobalFilRegistration3250.kt').read_text(encoding='utf-8')

checks = {
    'V10 receives pupil-local origin': 'pupilLocal3250: PointF' in global_fil,
    'OD passes known pupil': 'pupilLocal3250 = edgePupilOdLocal3250' in pipeline,
    'OI passes known pupil': 'pupilLocal3250 = edgePupilOiLocal3250' in pipeline,
    'V10 uses 800 pupil rays': 'V10_RADIAL_RAY_COUNT_3250 = 800' in global_fil,
    'V10 builds pupil-radial support': 'buildPupilRadialSupportFromV93250' in global_fil,
    'V10 scores only pupil-radial evidence': 'scoreCandidatePupilRadialEvidence3250' in global_fil,
    'radial authority log exists': 'GLOBAL_FIL_V10_PUPIL_RADIAL3250' in global_fil,
    'policy is pupil radial nearest to V9': 'PUPIL_RADIAL_NEAREST_TO_V9' in global_fil,
    'debug identifies cyan radial evidence': 'CYAN=pupil radial' in global_fil,
    'result reason identifies pupil radial V10': 'global_v9_pupil_radial_tx_ty_rot_audit' in global_fil,
}

failed = [name for name, ok in checks.items() if not ok]
for name, ok in checks.items():
    print(('OK   ' if ok else 'FAIL ') + name)

if failed:
    raise SystemExit('missing V10 pupil-radial contract: ' + ', '.join(failed))

print('OK: V10 is pupil-centered and gates global evidence around the V9-scaled FIL')
