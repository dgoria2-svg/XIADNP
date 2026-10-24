# Experimento: composición Precal–RGB normalizada

Base: `integration/jugoprex-precal-20261023` (`60a0198`).
Rama: `experiment/precal-rgb-normalized-vertex-20261024`.

## Recorrido activo

FIL físico → encaje fijo de escala por aro en Precal → refinamiento de centro y giro → normalización rígida común del recorte → referencias del puente → proyección INTERNAL→FRONTAL una sola vez → orientación inicial por pupil line → ajuste común de Y/giro con X derivada de midline → composición blanca/celeste → las polilíneas oficiales → radial/V8 → V9 → V10 → resultados.

La normalización gira el frente entero; no aplana OD y OI independientemente. Sus diferencias de orientación permanecen en `left/right.angleRad3250`. Todas las imágenes, cruces, radiales, centros FIL y JSON se expresan en el marco normalizado. El JSON conserva la base de la transformación inversa.

El puente es la separación horizontal de los extremos nasales internos observados, después de normalizar. No es automáticamente la medida física de la pestaña del puente. Su centro guía X sobre `midXAt(yPuente)`; los dos aros no se recentran sobre pupilas por separado. El ajuste residual se limita al rango del matcher existente: Y ±10 mm, giro ±5°. La escala de proyección no se optimiza.

El encaje FIL fuente parte del matcher grueso existente (ángulos -12,-6,0,6,12° y ambos espejos) y refina ±6° en pasos de 1°, seguido de ±1° en pasos de 0,25°. No es un buscador de orientaciones arbitrarias de 360°. El eje 0–180 es la referencia conservada del FIL colocado. El soporte inicial mínimo se mantiene en 35%; la robustez en capturas reales sigue pendiente.

## Composición y rechazo

La banda blanca/verde/celeste es la única entrada del experimento. Celeste procede del binario observado de otra captura de Precal; no se rasteriza el FIL para fabricar puntos. Cada polilínea conserva procedencia. Si no hay registro disponible y composición bilateral, la captura se rechaza antes de ejecutar V8/V9/V10. No se selecciona el fallback RGB anterior.

No cambian las fórmulas internas ni la selección final de V8/V9/V10. La rama conserva la selección de salida V10 y el camino a ResultsActivity y BOX manual.

## Dónde aparece Z

| Etapa | Aplicación en esta rama | Unidad / estado |
|---|---|---|
| MediaPipe | Diferencia puente nasal–media de iris | Coordenada relativa; no mm |
| Proyección Precal al rostro | `guess * (1 + abs(deltaZ))`, uniforme para OD+puente+OI | Factor experimental heredado, aplicado una vez en la proyección |
| Búsqueda de pose | Escala anterior bloqueada; Y/giro comunes | No ajusta Z |
| Salida V10 | DNP × Z; puente OMA ÷ (2Z−1) | Conversión heredada conservada para comparar; no modifica FIL/pose |
| BOX manual | Recalcula V10 bruto y aplica el mismo factor final | No vuelve a aplicar sobre métricas ya corregidas |

El factor `1+deltaZ` no está calibrado como perspectiva física; `2Z−1` tampoco se vuelve físicamente demostrado por esta implementación. Se conservan explícitamente para observar sus efectos, no como derivación de una distancia al vértice.

Una similitud global mantiene aro–puente–aro. Por ejemplo, puente fuente 17 mm, referencias separadas 65 mm y factor 1,03: el escalado anterior de radios alrededor de cada cruz producía 15,56 unidades de separación; el escalado global produce 17,51. Es un ejemplo geométrico, no una medición de una captura.

## Lectura en mm

Resultados muestra factor Z sin unidad, el proxy Z iris–puente en mm estimados y la distancia al vértice como **no medida**. El proxy usa `abs(deltaZ) * anchoStillPx / (diametroIrisMedioPx / 11,7 mm)`. Se omite si falta algún iris o sus diámetros difieren más de 25%. Depende de iris nominal y del modelo; no tiene validación métrica.

El vértice posterior requiere la distancia entre superficie posterior de la lente y vértice corneal. Los landmarks actuales son iris y piel del puente nasal, por lo que no proporcionan esas dos superficies. `vertexDistanceMm3250` permanece NaN; no se publica el proxy con un nombre anatómico incorrecto. Una corrección de perspectiva física requeriría además distancia de cámara a los planos y referencia métrica validada; no basta multiplicar el Z relativo por 1000.

## Dibujos y logs

- `PRECAL_FIL_AXES_*.png`: binario fuente normalizado, FIL colocado, ejes particulares y puente.
- `PRECAL_NORMALIZED_FACE_*.png`: RGB blanco, fuente Precal celeste, coincidencias verdes, pupil line amarilla, midline azul y centro del puente magenta. Se guarda también al rechazar la pose, en debug.
- `PRECAL_GUIDED_EVIDENCE_*.png`, `PRECAL_GUIDED_BINARY_*.png`, `PRECAL_GUIDED_POLYS_*.png`: composición y polilíneas realmente entregadas al pipeline.
- `PRECAL_NORMALIZED_RGB3250`: puente, escala, factor Z, Y/giro y cobertura OD/OI.
- `Z_APPLICATIONS3250`: profundidad relativa, proxy estimado en mm y aplicaciones de Z.

## Prueba en dispositivo

Repetir capturas en metal y acetato. Comparar ejes FIL fuente, puente, orientación de pupil line, pose residual, coincidencias RGB/Precal y polilíneas. Comprobar que el puente y la forma no cambian al trasladar o girar el frente. Verificar V8, V9, V10, resultado y BOX manual con el mismo still. La repetibilidad submilimétrica no queda demostrada por las pruebas sintéticas.

## Verificación de esta implementación

- `:app:compileDebugKotlin :app:testDebugUnitTest`: BUILD SUCCESSFUL; 78 pruebas, 20 suites, cero fallos/errores/omitidas. Última ejecución también verificada en modo offline tras resolver dependencias.
- Incluye prueba Robolectric de registro perfecto de binarios observados con centro de puente diferente del centro interpupilar, sin Z relativo disponible, y conservación exacta de la máscara proyectada.
- Pruebas de normalización reversible, conservación del puente, diferencias de ejes, reflejo único, refinamiento subpíxel y unidades de Z.
- La prueba de X guiada por midline pasa con la implementación real y falla al sustituir la derivación de X por cero en una copia temporal del matcher. La copia alterada no forma parte de la rama.
- Revisión independiente: corregidos dibujos de composición desactivados y JSON que mezclaba coordenadas originales/normalizadas.
- No se generó APK de distribución ni se ejecutó una captura en teléfono en este entorno.
