# Paridad del FIL de Precal con PrecalDemolens test-jugoprex

## Objetivo autorizado
Hasta la construcción del FIL entregado a Results, usar exactamente los algoritmos de Demolens `test-jugoprex`. La captura experimental del frente del armazón y la posterior proyección hacia Face son extensiones independientes de DNPxIA: no intervienen en el contorno generado por la primera fase.

## Captura inicial, exclusivamente FIL_OFF
- Preview de la fase FIL: espacio completo `fitCenter` como jugoprex y CameraX con `Preview 1280x960`, `ImageAnalysis 640x480`, `ImageCapture` calidad JPEG 100 `CAPTURE_MODE_MINIMIZE_LATENCY` y binding directo de los tres use cases; sin `ViewPort` añadido por DNPxIA al primer JPEG.
- La guía del círculo de 100 mm usa la cadena de jugoprex: gris Y -> máximo 600 px -> histograma ecualizado -> Gaussian 7x7 -> máscara de highlights >=245 -> cierre 3x3 -> reemplazo por gris 250 -> Hough `dp 1.2, minDist .6*minDim, param1 160, param2 32, radio .18..48*minDim`.
- Dos fotogramas para armar y desarmar; un segundo de cuenta atrás. Cámara/overlay se transforman con matrices CameraX existentes para respetar coordenadas de la vista.
- CINCO fotos sin flash, 180 ms de separación, decodificadas a máximo 2800 px, y elección por geometría, pose y calidad fotométrica. En `PrecalBurst3250` se conserva la selección en streaming con el **mismo comparador** de `test-jugoprex`; la retención de una sola candidata evita uso extra de memoria, sin variar la ordenación.

## Módulos fotométricos portados sin modificación algorítmica
| Código `test-jugoprex` | Implementación aislada para `FIL_OFF` | SHA origen |
|---|---|---|
| `PrecalEdgeMap3250.kt` | `JugoprexFirstCaptureCoreEdgeMap3250.kt` | `dce8d0b67d9d97f339473d16fa11d28fca9b7690` |
| `SignedEdgeGeometry3250.kt` | `JugoprexFirstCaptureGeometry3250.kt` | `6d4dc3ec0f8d4f465e2ada1cbb86a3d33aef8df0` |
| `SignedEdgePreprocessor3250.kt` | `JugoprexFirstCapturePreprocessor3250.kt` | `559eefed4f780cd1c33e61535e3e7a77220a48aa` |
| `SignedEdgeDrawingTracer3250.kt` | `JugoprexFirstCaptureSignedEdgeTracer3250.kt` | `0f7160d1971259c56fd573303bb3f2ad195e2cf2` |
| `LensTracer.kt` | `JugoprexFirstCaptureLensTracer3250.kt` | `6ddb8b30bf30f7413b9d36c2a6fa142c67e80c27` |
| `LightingQuality3250.kt` | `JugoprexFirstCaptureLightingQuality3250.kt` | `90a22a8dd03fdd3fc35b03c38bfe392e00546397` |

Comparación fuente a fuente: seis archivos **idénticos** tras normalizar paquete y renombrar símbolos para aislar el camino. No hay ajustes de umbral, compensación adicional ni fallback.

`JugoprexFirstCaptureEdgeMap3250.kt` reproduce el adaptador bitmap/ROI original. `JugoprexFirstCaptureRectifier3250.kt` copia el cuerpo completo de `TemplateGeometryRectifier3250` de origen `eaff44f6d1def75b0490bc64fca4231097269ade`, adaptando únicamente nombre del objeto, dependencia de EdgeMap y el tipo compartido `TemplateGeometryResult3250`. Comparación estática: cuerpo completo idéntico luego de esas sustituciones. Conserva homografía, canvas 1500 px, calibración Ø100 y auditoría de aros laterales independiente.

La salida de `JugoprexFirstCaptureLensTracer3250.trace` es `PrecalMetrics` con campos idénticos a jugoprex. `ShapeTraceResult`, `FilReconstruction3250` y `OutlineToFil` mantienen sus algoritmos originales. El Results de DNPxIA consume estos datos ópticos y **se mantiene intacto** para no borrar controles existentes de Face, Z, OMA y frontal.

## FRONT_ON y Video3D
- `FRONT_ON` sigue usando **tres fotos** con flash y el rectificador propio de DNPxIA; antes abre un preview diferente, con razón A4 `210:297`, selector estricto 4:3 y `ViewPort` compartido para la etapa frontal.
- El movimiento Video3D guiado de Precal con círculos laterales y PnP sigue después de elegir el FIL, antes de la foto FRONT_ON. Solo diagnóstico y sin autoridad sobre el FIL.
- Face, calibración de z del rostro, decisiones de proyección y V5 congelada: no modificadas.

## Verificación pendiente
- Comparación estática verificada de los algoritmos portados, conexiones de llamadas y configuración de cinco tomas.
- **No se ejecutó compilación Android/Gradle ni prueba física en teléfono.** La paridad en cálculos está respaldada por código fuente, pero no debe declararse equivalencia empírica 1:1 hasta obtener JPEG comparables y confrontar rectificación, px/mm, 800 radios y resultados OMA con la app Jugoprex en el mismo escenario.
- Diferencias deliberadas por integración: manejo de errores/actividad, selección de la mejor foto en streaming (mismo comparador), interfaz Results y etapa frontal posterior. No confundirlas con alteraciones del modelo FIL.
