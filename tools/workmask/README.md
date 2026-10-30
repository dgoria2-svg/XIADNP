# FACE: WorkMask, RGB, Precal y pose final editable

El camino activo es `WorkMaskPrecalMatch3250`, después de landmarks y pupilas.
Tiny/ONNX, proyecciones anteriores, radial y comparaciones siguen fuera del flujo.
WorkMask es límite de búsqueda; ni su contorno ni su caja definen la escala.
Los gradientes se calculan sobre RGB original antes de aplicar ese límite.
GrabCut y su morfología no se modifican en este cambio.

## Registro y corrección común

El punto medio del puente observado de Precal arranca sobre la midline oficial
ROI en `bridgeRowYpxGlobalForRoi`. La escala inicial viene de distancia pupilar /
distancia entre centros de FIL de Precal; es solo una estimación. La búsqueda
compara evidencia de Precal con RGB dentro de WorkMask, mediante soporte positivo
por sectores. Una única matriz transporta todo el frente y los FIL. Se permite
anisotropía común; no hay giros independientes por ojo.

Tras el match se buscan los dos contactos nasales RGB cerca de los contactos
observados de Precal. Si el puente crudo es finito, positivo y difiere de su
referencia como máximo `max(0,5 mm, 5%)`, se calcula:

`factor = puenteRGBConPoseCruda / puentePrecal`

Se multiplican las escalas X/Y comunes por ese factor alrededor del punto medio
del puente registrado. Ambos FIL y sus centros viajan con la misma corrección.
No se fija 2,7%: el cociente se calcula en cada toma. Los umbrales RGB
(6/8 sectores por aro, 40% sectorial y 60% global) siguen en los diagnósticos,
pero ya no bloquean las métricas experimentales o el editor de una pose finita
con coincidencias. La calibración por puente conserva su control de contactos y
tolerancia; si no está disponible, se conserva la pose base como experimental y
el puente queda disponible solo si ambos contactos fueron observados.
Una pupila ausente no genera métricas oculares. Las presentes deben estar en FIL
para publicar sus medidas automáticas; una pose editable puede abrirse para
corregir ese encaje incluso si el cálculo automático está rechazado.

**El puente ahora calibra la escala.** Su igualdad posterior con la referencia
no es una validación independiente. El JSON conserva puente antes de corrección,
factor, matrices, puntajes, sectores, cobertura, coincidencias y error del match
crudo y del corregido. El fit corregido se vuelve a evaluar contra el mismo RGB.
No se convierte un rechazo RGB de cobertura en un match aceptado; el estado de
medición es `EXPERIMENTAL_BRIDGE_SCALE`, nunca una validación clínica.

## Métricas, Results y corrección manual

`WorkMaskMetricFrame3250` guarda la inversa afín desde la foto GLOBAL orientada
hasta los milímetros de Precal. Las métricas automáticas y manuales usan esa
misma conversión, incluidas anisotropía, giro y espejo. Se conservan las unidades
físicas del FIL. No hay un segundo factor Z de salida.

Results vuelve a usar `DnpResultsRoiRenderer3250`: recortes por ojo hasta midline,
puntos del FIL corregido, pupilas, altura y diámetro útil. En este camino el FIL
se dibuja amarillo y el diámetro métrico se transporta por la misma matriz,
por lo que puede verse elíptico bajo anisotropía. El puente se dibuja con los
contactos RGB usados, sin sustituirlos por otra separación nasal del FIL.

El snapshot manual usa schema 3 y fuente `WORKMASK_RGB_FINAL_POSE`; guarda foto
color, FIL global corregido, pupilas, midline, contactos disponibles e inversa global
foto->mm, además de si el puente calibró la escala. Puede existir sin ambos
contactos: las medidas oculares siguen siendo editables y el puente queda en NaN. El botón de ajuste abre esa misma geometría. BOX modifica los cuatro
límites sin giro nuevo y conserva la calibración de la pose final. El recálculo
y render de estas sesiones no entran por V10/Z. Schema 2 conserva su ruta previa.
Results muestra los valores de medición y permite el ajuste manual. No muestra
puente crudo, hipótesis 2Z, origen, Z iris-puente ni factor Z. Esos datos permanecen
en la auditoría; el puente principal usa la medida final, no un texto diagnóstico.

La captura suministrada dio factor de puente 1,027036 y factor hipotético de
landmarks `1+DeltaZ=1,022049`. Este test no aplica otro factor Z encima de la escala por puente. Las posibles
conversiones en distintas etapas de Precal y FACE quedan para análisis posterior.

## Archivos y logs

En `Pictures/medirDNP`, separados y con el mismo prefijo `WORKMATCH_<id>`:

- `_MASK_GRABCUT_RAW.png`: binario después de GrabCut.
- `_MASK_WORK_FINAL.png`: binario tras morfología, componentes, relleno y grow4.
- `_INPUT_RGB.png`: RGB limitado por WorkMask.
- `_PRECAL_FIL.png`: Precal con colocaciones originales de FIL.
- `_RGB_MATCH.png`: RGB cian, muestras proyectadas sin apoyo magenta y apoyadas blancas.
- `_FIL_RGB.png`: diagnóstico de pose corregida y métricas candidatas.
- `_IRIS_OD.png`, `_IRIS_OI.png`: ampliaciones del promedio de cinco puntos y centro nativo.

No hay lámina combinada. Los binarios no tienen cabecera ni reescalado. Los dos
se guardan antes del match, aunque este falle. Results usa además el recorte
habitual en caché, cuya URI figura en el JSON. El snapshot editable también queda
en caché y se entrega al launcher existente de Results.

`Download/medirDNP/WORKMATCH_<id>_AUDIT.json` conserva la auditoría.
Logs: `WORKMATCH3250 phase=SEED`, `phase=BRIDGE_SCALE`, `phase=FIL_POSE`,
`WORKMATCH_METRICS3250`, `MANUAL_WORKMATCH_METRICS3250`, `phase=MASK_STAGES`.

El origen de iris ahora es el landmark central nativo 468/473. El promedio de
cinco puntos se conserva solo como auditoría, con la misma pareja y orden visual.
El círculo cian de `_IRIS_*` marca el centro nativo USADO y la cruz blanca marca el
promedio anterior; dx/dy es la corrección promedio->centro nativo. También se usa
el Z de esos puntos nativos en la auditoría de profundidad. No hay desplazamiento
fijo ni seguimiento del reflejo del flash. SDK y modelo MediaPipe no cambian. La corrección no modifica la captura Precal ni sus
compensaciones previas. Los límites anatómicos/continuidad de WorkMask siguen
pendientes de un experimento separado.

Verificación: compilación aislada de registro, matriz métrica, sesión manual y
renderer; pruebas numéricas con giro, anisotropía, espejo, escala por puente,
round-trip schema3, compatibilidad schema2, igualdad auto/manual y edición BOX
real sin aplicar otra vez Z. Se incluye `WorkMaskMetricFrame3250Test` para el
entorno Robolectric existente. Compilación de APK, render y captura física se
comprueban en el teléfono; estas pruebas no establecen exactitud óptica.

## Campo calculado de vértice

`WorkMaskVertexEstimate3250` convierte por ojo `(Z_iris - Z_puente) * anchoFoto /
pxmmX_final`. La asociación visual->OD/OI es la misma de las pupilas; datos ausentes,
escala inválida o diferencias negativas producen NaN. Es una estimación de piel
nasal a iris a partir de profundidad RELATIVA del modelo, no una medición de córnea
a superficie posterior de lente. La UI la llama calculada (estimada).

`MeasurementResult.vertexCalculatedOdMm3250`, `vertexCalculatedOiMm3250` y
`vertexCalculationSource3250` la transportan y conservan al editar BOX.
`vertexDistanceMm3250` sigue reservado a una distancia física medida y no se
rellena desde este cálculo. No se usa iris nominal 11,7 mm para esta conversión;
se usan los px/mm de la pose final. El cálculo no modifica DNP, altura o escala.
