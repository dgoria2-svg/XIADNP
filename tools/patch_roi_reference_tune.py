from pathlib import Path

PIPELINE = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt')
BURST = Path('app/src/main/java/com/dg/precaldnp/ui/DnpBurstMeasureOrchestrator3250.kt')
CAPTURE = Path('app/src/main/java/com/dg/precaldnp/ui/DnpFaceCaptureActivity.kt')

p = PIPELINE.read_text(encoding='utf-8')

marker = '    private const val DEBUG_DNP_EDGE_COMPARE_3250 = true\n\n'
insert = (
    '    private const val DEBUG_DNP_EDGE_COMPARE_3250 = true\n\n'
    '    // Geometría temporal de referencia: conserva el ancho por ojo de la lógica\n'
    '    // legacy, pero acerca la altura del ROI al gray de referencia (~306 px\n'
    '    // para expH~191 px). No reescala imagen: sólo define el recorte.\n'
    '    private const val ROI_REFERENCE_HEIGHT_SCALE_3250 = 1.13f\n\n'
)
if 'ROI_REFERENCE_HEIGHT_SCALE_3250' not in p:
    if marker not in p:
        raise SystemExit('constant marker not found')
    p = p.replace(marker, insert, 1)

old_common = '''        val commonDistMidToPupil3250 =
            max(
                distMidToPupilOd3250,
                distMidToPupilOi3250
            )

        val commonRoiW3250 =
            max(
                commonDistMidToPupil3250 / 0.33f,
                (expWpx * 1.40f)
                    .coerceAtLeast(
                        expWpx + 80f
                    )
            )
                .coerceIn(
                    180f,
                    stillBmp.width * 0.95f
                )

        val commonRoiH3250 =
            (expHpx * 1.60f + 90f)
                .coerceIn(
                    180f,
                    stillBmp.height * 0.90f
                )

        Log.d(
            TAG,
            "ROI_COMMON_SIZE3250 " +
                    "odDist=${fmt13250(distMidToPupilOd3250)} " +
                    "oiDist=${fmt13250(distMidToPupilOi3250)} " +
                    "commonDist=${fmt13250(commonDistMidToPupil3250)} " +
                    "commonW=${fmt13250(commonRoiW3250)} " +
                    "commonH=${fmt13250(commonRoiH3250)}"
        )
'''
new_common = '''        Log.d(
            TAG,
            "ROI_REFERENCE_INPUT3250 " +
                    "odDist=${fmt13250(distMidToPupilOd3250)} " +
                    "oiDist=${fmt13250(distMidToPupilOi3250)} " +
                    "expW=${fmt13250(expWpx)} expH=${fmt13250(expHpx)} " +
                    "heightScale=${fmt23250(ROI_REFERENCE_HEIGHT_SCALE_3250)}"
        )
'''
if old_common in p:
    p = p.replace(old_common, new_common, 1)

old_call = '''            expWpx = expWpx,
            expHpx = expHpx
        )'''
new_call = '''            expWpx = expWpx,
            expHpx = expHpx,
            heightScale = ROI_REFERENCE_HEIGHT_SCALE_3250
        )'''

if p.count('heightScale = ROI_REFERENCE_HEIGHT_SCALE_3250') < 2:
    anchor = p.find('// Geometría estable por ojo.')
    if anchor < 0:
        anchor = p.find('// Geometría por ojo, sin resize.')
    if anchor < 0:
        raise SystemExit('per-eye ROI anchor not found')
    head, tail = p[:anchor], p[anchor:]
    if tail.count(old_call) < 2:
        raise SystemExit('expected two per-eye ROI calls not found')
    tail = tail.replace(old_call, new_call, 2)
    p = head + tail

p = p.replace(
    '// Geometría estable por ojo. No forzar una caja común ni alinear la Y\n'
    '        // de ambas pupilas al bridge: cada ojo conserva su pupil.y real.',
    '// Geometría por ojo, sin resize. Conserva pupil.y real y el ancho legacy;\n'
    '        // sólo se reduce la altura para aproximar el gray de referencia.'
)
p = p.replace('"ROI_LEGACY_GEOMETRY3250 " +', '"ROI_REFERENCE_GEOMETRY3250 " +', 1)
p = p.replace('"ROI_Y_ALIGNED3250 " +', '"ROI_PER_EYE_FINAL3250 " +', 1)

needle = '''                        "roiOiT=%.2f roiOiB=%.2f " +
                        "deltaTop=%.3f deltaBottom=%.3f",'''
repl = '''                        "roiOiT=%.2f roiOiB=%.2f " +
                        "odSize=%.1fx%.1f oiSize=%.1fx%.1f " +
                        "deltaTop=%.3f deltaBottom=%.3f",'''
if needle in p:
    p = p.replace(needle, repl, 1)
    args_old = '''                roiOiRectF.top,
                roiOiRectF.bottom,
                roiOiRectF.top - roiOdRectF.top,
                roiOiRectF.bottom - roiOdRectF.bottom'''
    args_new = '''                roiOiRectF.top,
                roiOiRectF.bottom,
                roiOdRectF.width(),
                roiOdRectF.height(),
                roiOiRectF.width(),
                roiOiRectF.height(),
                roiOiRectF.top - roiOdRectF.top,
                roiOiRectF.bottom - roiOdRectF.bottom'''
    if args_old not in p:
        raise SystemExit('final ROI log args not found')
    p = p.replace(args_old, args_new, 1)

PIPELINE.write_text(p, encoding='utf-8')

b = BURST.read_text(encoding='utf-8')
b = b.replace(
    '         * 1) CameraX captura el burst completo a JPG temporales.\n'
    '         * 2) Al terminar la adquisición se calcula sharpness sobre copia chica.\n'
    '         * 3) Se elige UNA sola foto: mayor sharpness global, sin obligar fase.\n'
    '         * 4) Sólo esa foto entra una vez a DnpFacePipeline3250.',
    '         * 1) CameraX entrega cada candidato como ImageProxy a resolución completa.\n'
    '         * 2) Sharpness se calcula sobre el ImageProxy; no reduce la imagen medida.\n'
    '         * 3) Sólo la mejor hasta ese momento se persiste como PNG lossless full-res.\n'
    '         * 4) Al cerrar el burst queda UNA ganadora y entra una sola vez al pipeline.'
)
BURST.write_text(b, encoding='utf-8')

c = CAPTURE.read_text(encoding='utf-8')
c = c.replace(
    '// Se capturan hasta 10 JPG temporales dentro de 3 s.',
    '// Se capturan hasta 10 ImageProxy dentro de 3 s; sólo la mejor queda como PNG lossless.'
)
CAPTURE.write_text(c, encoding='utf-8')

print('ROI reference patch applied')
