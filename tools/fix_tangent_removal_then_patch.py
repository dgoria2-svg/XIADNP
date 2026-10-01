from pathlib import Path
import runpy

p = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt')
s = p.read_text(encoding='utf-8')

old = '''                // V2: cortar quiebres bruscos antes del filtro estructural.\n                // No une fragmentos y no usa FIL/pupila/escala/pose.\n                val tangentCutDiscard3250 =\n                    com.dg.precaldnp.vision.PolylineTangentCutDiscard3250.cutAndDiscard3250(\n                        eyeLabel3250 = eyeLabel3250,\n                        input3250 = raw3250.polylines\n                    )\n\n'''

if old not in s:
    raise SystemExit('exact tangent-cut block not found')

s = s.replace(old, '', 1)
s = s.replace(
    '                    input3250 = tangentCutDiscard3250,',
    '                    input3250 = raw3250.polylines,',
    1,
)
p.write_text(s, encoding='utf-8')

runpy.run_path('tools/patch_v9_v10_sequence.py', run_name='__main__')
