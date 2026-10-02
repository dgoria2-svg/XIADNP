from pathlib import Path

p = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt').read_text(encoding='utf-8')

checks = {
    'old OD source built': 'val oldEdgePolysOd3250 =' in p and 'eyeLabel3250 = "OD_OLD"' in p,
    'old OI source built': 'val oldEdgePolysOi3250 =' in p and 'eyeLabel3250 = "OI_OLD"' in p,
    'old OD uses detectorInput': 'edgeU83250 = edgePackOd3250.detectorInputU83250' in p,
    'old OI uses detectorInput': 'edgeU83250 = edgePackOi3250.detectorInputU83250' in p,
    'old OD same periocular filter': 'oldEdgePolysOdUsed3250 =' in p and 'input3250 = oldEdgePolysOd3250.polylines' in p,
    'old OI same periocular filter': 'oldEdgePolysOiUsed3250 =' in p and 'input3250 = oldEdgePolysOi3250.polylines' in p,
    'old OD dump': 'OD_POLY_OLD_EDGEMAP_3250.png' in p,
    'old OI dump': 'OI_POLY_OLD_EDGEMAP_3250.png' in p,
    'new OD dump': 'OD_POLY_NEW_V2_3250.png' in p,
    'new OI dump': 'OI_POLY_NEW_V2_3250.png' in p,
    'gray OD dump': 'OD_GRAY_CLEAN_3250.png' in p,
    'gray OI dump': 'OI_GRAY_CLEAN_3250.png' in p,
    'comparison log': 'DNP_POLY_OLD_NEW_COMPARE3250' in p,
}

failed = [name for name, ok in checks.items() if not ok]
for name, ok in checks.items():
    print(('OK   ' if ok else 'FAIL ') + name)
if failed:
    raise SystemExit('missing contract: ' + ', '.join(failed))
