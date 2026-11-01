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

Se propone multiplicar las escalas X/Y comunes por ese factor alrededor del punto
medio del puente registrado. Antes de aplicarlo se vuelve a comprobar el mismo
RGB con la misma tolerancia en píxeles: puntaje, cantidad de correspondencias y
sectores soportados de ninguno de los dos aros pueden empeorar. Si empeoran,
se conserva la pose del match y el motivo es `RGB_SUPPORT_DEGRADED`; el cociente
propuesto y sus resultados siguen en JSON. No se invierte ni se reemplaza por un
factor manual. Los contactos RGB son píxeles cercanos, no extremos nasales
homólogos verificados: se identifica esa limitación en logs/JSON. Ambos FIL y sus centros viajan con la misma corrección.
No se fija 2,7%: el cociente se calcula en cada toma. Los umbrales RGB
(6/8 sectores por aro, 40% sectorial y 60% global) siguen en los diagnósticos,
pero ya no bloquean las métricas experimentales o el editor de una pose finita
con coincidencias. La calibración por puente conserva su control de contactos,
tolerancia y soporte RGB; si no está disponible, se conserva la pose base como experimental y
el puente queda disponible solo si ambos contactos fueron observados.
Una pupila ausente no genera métricas oculares. Las presentes deben estar en FIL
para publicar sus medidas automáticas; una pose editable puede abrirse para
corregir ese encaje incluso si el cálculo automático está rechazado.

**El puente ahora calibra la escala.** Su igualdad posterior con la referencia
no es una validación independiente. El JSON conserva puente antes de corrección,
factor, matrices, puntajes, sectores, cobertura, coincidencias y error del match
crudo y del corregido. El fit corregido se vuelve a evaluar contra el mismo RGB.
Las métricas disponibles y `rgbMatchAccepted` se registran por separado.
No se convierte un rechazo RGB de cobertura en un match aceptado; el estado de
medición es `EXPERIMENTAL_BRIDGE_SCALE`, nunca una validación clínica.

## Métricas, Results y corrección manual

`WorkMaskMetricFrame3250` guarda la inversa afín desde la foto GLOBAL orientada
hasta los milímetros de Precal. Las métricas automáticas y manuales usan esa
misma conversión, incluidas anisotropía, giro y espejo. Se conservan las unidades
físicas del FIL. No hay un segundo factor Z de salida.

Results agrega una proyección métrica de la sesión real junto a la foto,
construida por `WorkMaskMetricDiagram3250`. Contornos y pupilas se convierten con
la misma inversa usada para las cifras; no se colocan a partir de DNP/altura ni
se normaliza cada ojo. Se conserva el FIL físico, giro original, separación y
altura medida hasta la intersección real en X pupilar. Una sola escala uniforme
muestra ambos ojos, círculos útiles, midline y contactos. Solo se refleja TODO
el dibujo para mostrar OD a la izquierda; no hay deformación por ojo. Esta
proyección permite auditar geometría, no valida la correspondencia experimental.
El PDF existente conserva su gráfico reconstruido; no se cambió en esta revisión.

Results vuelve a usar `DnpResultsRoiRenderer3250`: recortes por ojo hasta midline,
puntos del FIL corregido, pupilas, altura y diámetro útil. En este camino el FIL
se dibuja amarillo y el diámetro métrico se transporta por la misma matriz,
por lo que puede verse elíptico bajo anisotropía. El puente se dibuja con los
contactos RGB usados, sin sustituirlos por otra separación nasal del FIL.

El snapshot manual usa schema 3 y fuente `WORKMASK_RGB_FINAL_POSE`; guarda foto
color, FIL global corregido, pupilas, midline, contactos disponibles e inversa global
foto->mm, además de si el puente calibró la escala. Puede existir sin ambos
contactos: las medidas oculares siguen siendo editables y el puente queda en NaN. El botón de ajuste abre esa misma geometría. BOX modifica los cuatro
límites como observaciones del frente. Para schema 3 se ajusta UNA transformación
común a ambos contornos solicitados: traslación y escalas X/Y en los ejes de Precal,
conservando giro y espejo. El ajuste de mínimos cuadrados usa correspondencias de
los puntos originales en mm y las proyecciones pedidas por ambos BOX; un ojo no
editado conserva su contorno como observación. No se permite un giro por ojo.
El verde muestra esa pose común (puede diferir de un BOX incompatible con el otro).
La matriz inversa se recalibra: DNP, altura, diámetro, puente y profundidad calculada
usan los nuevos px/mm. Se conservan los milímetros del FIL. El recálculo y render
no entran por V10/Z. Schema 2 conserva su calibración y ruta previa.

El editor tiene recortes COLOR independientes, alrededor de cada FIL con margen
físico, sin heredar el ROI binocular. La extracción de gray/edge se rebasa por
intersección y los puntos siguen globales. Aplicar comprueba los BOX actuales sin
exigir un segundo botón de confirmación. El snapshot conserva cada BOX editado;
Results recibe la nueva sesión y la restaura al volver a abrir y tras recreación.
Vista previa y exportación consumen la misma composición común que las métricas.
Results muestra además el porcentaje X/Y aplicado SOBRE el match crudo, incluyendo
la corrección por puente y el ajuste manual. No sustituye la auditoría cruda.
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
real, recalibración común del manual y conservación de mm/giro sin aplicar otra vez Z. Se incluye `WorkMaskMetricFrame3250Test` y `ManualBoxCommonPose3250Test` para el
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

## Toma 1793396043475

El log aportado corresponde a las imágenes: puente crudo 17,467424 mm frente a
17,97796 mm de referencia. Se aplicó factor 0,9716021 (-2,83979%), no una ampliación.
px/mm X pasó de 4,8713956 a 4,7330582; Y final 4,4341752. La coincidencia bajó de
54,199% a 49,316%; sigue rechazada por sectores en la auditoría. Igualar el puente
no asegura encaje de los aros. No se invierte el factor ni se impone el antiguo
+2,7% a otra captura. El manual anterior reescalaba contornos por ojo manteniendo
4,7330582 px/mm, por eso DNP no cambiaba; esta revisión recalibra la pose común.

En esta revisión ese candidato de puente se rechaza si reproduce la pérdida de
soporte observada; no se fuerza el 17,467 a 17,978 a costa del resto del aro.
`BRIDGE_CONTACTS` registra predicción cruda y píxel observado por lado, radio,
definiciones y `identityVerified=false`. Perspectiva frente/dorso es hipótesis;
la selección de contactos aún no distingue superficie/material homólogo.

## Recortar la captura antes de procesar

El camino activo ahora sigue este orden: captura original -> ROI bilateral
existente de FACE (unión pixel-cover de OD/OI) -> un único bitmap recortado ->
WorkMask/GrabCut -> RGB Di Zenzo/P99/Lab -> correspondencia Precal/FIL.
El constructor del ROI se ejecuta antes del retorno del camino activo. WorkMask
no calcula otro ROI. Los procesadores reciben el bitmap ya recortado, a resolución
original, y no vuelven a recortarlo ni redimensionarlo. Las semillas y exclusiones
anatómicas se convierten al mismo origen local. P99 se recalcula sobre ese recorte;
se conservan fórmula, umbrales, morfología y guardas de escala por puente.

La geometría fuente Precal/FIL conserva sus unidades y una pose común la proyecta
al recorte. El origen global del ROI se suma al exportar Results/manual y se incluye
en la inversa de métricas. Los recortes de presentación por ojo siguen separados.
El diagnóstico del iris también lee del bitmap bilateral usando puntos locales.
`WorkMaskRoiInput3250` libera el bitmap al terminar; si un recorte de foto completa
comparte el original, no recicla la captura del llamador.

`_ROI_RGB.png` guarda el recorte sin máscara. JSON/logs incluyen `roiXYWH`,
`roiSource=EXISTING_BILATERAL`, `croppedBeforeProcessing=true`,
`comparisonCropCount=1`, `workMaskOwnRoiCalculated=false`, escala de píxel 1,
P99 y umbral Lab. El cambio de contexto puede modificar GrabCut y los umbrales
estadísticos: esos valores se registran para contrastar la siguiente captura.

Verificación de esta revisión: compilación aislada de los módulos modificados y
sus dependencias directas; sintaxis de siete archivos, incluido FACE; cuatro
comprobaciones JVM con fixtures gráficos (píxeles/origen exactos, límites inválidos,
propiedad del bitmap y 18 inversiones con espejo/giro/anisotropía). Se agrega
`WorkMaskRoiInput3250Test` al entorno Robolectric existente. El harness local no
sustituye ejecución nativa de OpenCV/Robolectric ni compilación de APK; queda por
verificar la nueva captura y sus diagnósticos en el teléfono.

## ROI pupilar nominal 180 x 80 (2026-11-01)

Sustituye en el camino activo el constructor anterior por
`PupilSearchRoi3250`: ancho nominal 180 mm, altura nominal máxima 80 mm,
35% arriba (28 mm) y 65% abajo (52 mm) del punto medio de la línea pupilar.
La ventana rectangular conserva los ejes de la foto. No rota ni interpola.
Guess = separación horizontal entre semillas pupilares / 65, sin límites 3..12.
Es una escala nominal para buscar: no calibra métricas ni modifica el FIL.

Las dimensiones se redondean a píxeles y se cubre la ventana con floor/ceil
(máximo un píxel adicional por eje). Si excede la foto, sólo se intersecta con
ella: no se desplaza ni agranda. No participan HBOX/VBOX de Precal, mínimos de
180 px, márgenes de 80/90 px ni otra reducción horizontal al 90%.
Semillas no finitas, fuera de foto, con línea base degenerada, o recorte demasiado
pequeño fallan explícitamente. Monocular conserva la semilla de búsqueda
espejada existente, que nunca se convierte en segunda pupila métrica.

WorkMatch recibe esa geometría, recorta una sola vez y después procesa WorkMask,
RGB/P99/Lab y correspondencia sobre el mismo bitmap. Los diagnósticos `_ROI_RGB`,
`_MASK_GRABCUT_RAW`, `_MASK_WORK_FINAL`, `_RGB_MATCH` y `_FIL_RGB` mantienen ese
origen. JSON/logs identifican `PUPIL_GUESS_180X80_35_65`, Guess sin clamp,
180/80 nominales, fracciones 0.35/0.65, límites pedidos/efectivos, clipping,
`roiFilDimensionsUsed=false` y el origen real/espejado de las semillas.
Los constructores históricos no gobiernan el ROI del camino activo.

Verificación: cinco pruebas JUnit de la política geométrica (dimensiones,
35/65, Guess pequeño/grande, intercambio de ojos/giro, clipping e inválidos) y
análisis de sintaxis de los cuatro Kotlin modificados/agregados. La compilación
del APK y ejecución nativa en el teléfono quedan pendientes; no se altera SDK,
modelo, filtros RGB ni conversión física de las métricas.
