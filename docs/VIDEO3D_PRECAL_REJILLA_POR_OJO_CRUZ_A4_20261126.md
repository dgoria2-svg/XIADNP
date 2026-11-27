# Video3D Precal: rejillas por ojo ancladas a las dos cruces impresas

## Invariantes
- El **FIL de Demolens-jugoprex** (cinco fotos, rectificador, contorno, Results/OMA) es un sistema **2D independiente**. No se modifica ni se usa como evidencia Z.
- La reconstrucción experimental del **armazón** busca la superficie interior, vista desde adentro. El espesor del aro NO se suma ni se resta a Z.
- Las dos cruces **impresas en el A4** proporcionan dos orígenes físicos independientes para la búsqueda, uno por aro.
- **Ojo de la izquierda en la imagen** y **ojo de la derecha en la imagen** no equivalen automáticamente a OD/OI; se requiere validación de orientación antes de nombrar los ojos clínicamente.
- Los cuatro cuadrados A4 y la cámara solo definen pose, perspectiva y plano Z=0.

## Defecto identificado y corregido
El reconstructor anterior, en `estimatePrecal`, buscaba `goodFeaturesToTrack` en dos rectángulos amplios **debajo** de los cuatro marcadores inferiores. La ubicación vertical del armazón **debajo de los marcadores** era correcta, pero esas ROI no estaban restringidas al borde interior y podían triangular rasgos ajenos al aro. El primer intento de rejilla también falló: buscaba las cruces en `v=.87`, **encima de la fila inferior de cuadrados**, cuando las cruces impresas reales están en el recuadro del armazón, **debajo de esa fila**.

## Nuevo diagnóstico, exclusivamente en VIDEO3D_PRECAL
1. Se usa la geometría de los 4 marcadores solamente para buscar el vecindario aproximado de cada cruz del papel (`u=.26/.72`, `v=1.47`, búsqueda +/-20 px, modelo de plantilla observado el 26/11/2026).
2. Se acepta cada cruz **solo si se detectan ambas líneas oscuras ortogonales** sobre los píxeles observados. El candidato previsto no se sustituye silenciosamente si la detección falla.
3. Desde **cada cruz aceptada** se hacen 18 barridos angulares independientes, de 20° de separación, hasta la **primera transición observada de claro a oscuro** compatible con el borde. Se guarda la ubicación de cada transición; no se importan radios del FIL.
4. Si al menos 16 de 18 direcciones tienen evidencia, se compone una máscara de proximidad **exclusivamente en esos puntos observados**. La máscara se intersecta con el EdgeMap real del fotograma para acotar los puntos que Lucas–Kanade puede seguir. No se crean candidatos de contorno por interpolación.
5. Para la **vista de depuración**, los bordes observados delimitan 3 líneas verticales y 2 horizontales virtuales, con la cruz impresa como origen de cada ojo. **Las líneas son una guía**, no puntos 3D ni geometría FIL.
6. Se calculan por separado correspondencias y triangulaciones experimentales `rimLeft` y `rimRight`. Se registran cada cruz, puntuación de detección, 18 rayos, correspondencias y número de triangulaciones.
7. Se guarda en el ZIP `diagnostics/precal_eyes_cross_anchored_rim_grid.png` mostrando las cruces observadas, rejillas virtuales azules y puntos de borde observados verdes.

## Evidencia local con el ZIP del 26/11/2026
- Fotograma 12 de `VIDEO3D_PRECAL_1795697145183.zip`, imagen orientada: cruz izquierda en imagen (170,475), cruz derecha (294,478).
- Detección 2D: 18 transiciones de borde por aro en ese fotograma.
- Se realizó un prototipo local sobre píxeles originales, no inferencia de Z.
- El **objeto físico al que pertenece cada transición aún debe clasificarse** (borde interno óptico, cara interior, borde frontal, reflejo/patilla). El borde visible en la foto no garantiza por sí mismo una superficie Z.
- `metricAccepted=false` y `opticalMetricAuthority=false` se mantienen a propósito; el campo `geometryCriteriaMet` separa geometría candidata de medida verificada.

## Estado y límites
- Código conectado al reconstructor 3D, sin modificar FIL, Results, OMA ni Face.
- El detector asume las posiciones relativas **de esta versión del A4**. Otra plantilla requiere calibración explícita y test; no hay fallback silencioso.
- La nueva máscara restringe el seguimiento a cada aro, pero no impone identidad física entre fotogramas: sigue siendo necesario verificar continuidad por segmento, oclusión y pertenencia de superficie en la tercera vista.
- **Sin compilación Android en teléfono en este entorno.** Verificar Gradle y el nuevo archivo PNG/JSON con un ZIP de una captura real antes de aprobar.

## Auditoría numerada XYZ por fotograma (26/11/2026, experimento)
En el ZIP `VIDEO3D_PRECAL_*.zip`, dentro de `diagnostics/`, se suman:

- `precal_point_correspondences_xyz.csv`: una fila por seguimiento LK, con ID `L01…` y `R01…` (ojo **izquierdo/derecho en la imagen**, sin inferir OD/OI); posición observada en píxeles en los **tres fotogramas** y `paperXmm`, `paperYmm`, `paperZsignedMm`, además de coordenadas X/Y relativas a la cruz impresa correspondiente. Puede abrirse en Excel.
- `precal_point_correspondences_xyz.json`: los mismos datos, errores de flujo/reproyección, estados geométricos y nombres exactos de los PNG.
- `precal_points_frame_NN_baseline_A.png`, `precal_points_frame_NN_holdout.png`, `precal_points_frame_NN_baseline_B.png`: los tres fotogramas reales anotados con los **mismos IDs**. Verde: triangulación geométrica candidata; naranja: seguimiento 2D sin triangulación aceptada. En `holdout`, una X roja representa la reproyección de los candidatos tridimensionales.
- El PNG anterior `precal_eyes_cross_anchored_rim_grid.png` se conserva sin cambios de nombre.

**Trazabilidad:** el código conserva `sourceTrackIndex` al filtrar triangulaciones; por eso una discontinuidad o descarte **no renumera** otros puntos. Las coordenadas `xyzPaperMm` se expresan en el sistema métrico de los cuatro marcadores A4 de 150 mm, con Z firmado respecto al plano del papel; `xyzRelativeToPrintedCrossMm` resta la intersección de la cruz REAL con el papel, calculada por geometría de cámara. **No** aplica espesor del aro, `FIL`, ni calibraciones de Z correctivas.

**Limitación física:** el seguimiento LK y la triangulación no garantizan que el punto pertenezca a la **cara interior física del aro**; `interiorSurfaceVerified=false` incluso si se trianguló. Si se detecta la cruz pero ningún punto geométrico pasa, las imágenes muestran los candidatos 2D en naranja y el CSV mantiene X/Y/Z vacíos para ellos. `metricAccepted=false`, `opticalMetricAuthority=false`. La identidad de ID solo vale dentro de la captura y sus tres fotogramas, no entre ZIPs distintos.

**Pendiente de validación:** compilar en Android/Gradle, ejecutar en el teléfono y verificar los tres PNG, JSON y CSV del siguiente ZIP. El ZIP anterior no cambia retrospectivamente.

## Corrección específica: seguimiento anclado al A4 y gradientes reales (26/11/2026, experimento)

**Hallazgo reproducible en `VIDEO3D_PRECAL_1795732675528.zip`:** en el fotograma inicial, el barrido detecta 18 transiciones reales por aro, pero `goodFeaturesToTrack` elegía pocas esquinas y Lucas–Kanade partía del mismo pixel, aunque la cámara se había desplazado ~31 mm. El seguimiento saltaba a detalles ajenos y el control de papel triangulaba un único punto.

**Ahora** la reconstrucción PRECAL sigue directamente los rayos 0..17 observados. Predice únicamente la *ubicación inicial de búsqueda* de cada borde en las otras dos imágenes mediante la homografía de los cuatro cuadrados A4 detectados en cada fotograma. Lucas–Kanade produce los pixels reales finales, y se requieren: control de flujo inverso <= 0,8 px; residuo respecto del desplazamiento previsto <= 9 px; intensidad Scharr en tres imágenes >= 18 unidades (magnitud/16), y concordancia de orientación de gradiente >= 0,65 (módulo del coseno; no depende del signo de la transición). La geometría 3D exige además reproyección en el fotograma de control.

**La misma inicialización basada en cuatro marcadores se usa para el control independiente del papel**, con gate de desplazamiento <= 9 px. No se utiliza para inventar el movimiento observado, sino para evitar que LK caiga en un borde equivocado. El camino genérico original de Face no se modifica.

**Ensayo offline con fotogramas 03/13/24 de la captura anterior** (OpenCV 4.13 Python; pruebas *previas a los filtros completos de triangulación*): seguimiento de rayos con control de ida/vuelta: aro izquierdo de imagen 5 -> 13, derecho 7 -> 10. En el área plana A4, seguimiento de características de papel 1 -> 28, y 24 de estas quedan a <= 9 px de la predicción del papel. Son conteos de seguimiento 2D; no implican 3D validado, y tampoco predicen los conteos finales del nuevo APK.

**X sin compensación:** cada correspondencia 3D guarda `observedRayPaperPlaneXmm` (intersección del rayo visual de la fotografía con Z=0) y `observed3dXminusRayOnPaperXmm` (diferencia con X del punto 3D). Este valor **no** es aún `X_aro-X_FIL`: el ZIP no contiene correspondencia FIL-a-borde con la misma identidad física; `observed3dXminusRealFilXmm` queda nulo explícitamente. Nunca se corrige el FIL para forzar coincidencia.

**Pendiente indispensable:** compilación Android y ensayo real de los nuevos conteos; identificar la cara interior física y emparejar directamente los nodos FIL con el contorno observado. `metricAccepted=false` hasta superar todos los controles geométricos y ópticos.


## Implementación operativa A/B/C de X sin compensar (27/11/2026)

**No equiparar puntos del FIL con puntos visibles del aro.** El FIL físico en el plano es mayor; la comparación es entre las **extensiones de X**, no un matching 1:1 de vértices ni una corrección a la medición.

- **A:** ancho del contorno FIL medido originalmente con linterna/flash OFF, calculado sobre su `outlinePx` válido: `(max(x)-min(x))/metrics.pxPerMm`. Se adjunta a la sesión video **antes** de exportar el ZIP, luego de finalizar la captura frontal independiente. No se usa `curveBase=4` ni `FIL_PHOTO_RESULT`; no se altera el FIL ni su OMA.
- **B:** ancho **aparente observado del aro**, expresado en milímetros del plano A4: las transiciones luminosidad→oscuridad radial se validan con intensidad **Scharr en el fotograma inicial**, cada píxel se intersecta geométricamente con Z=0 usando PnP de cuatro marcadores, y se toma `max(Xpapel)-min(Xpapel)` de todos los rayos disponibles. Se requieren al menos 16/18 y los dos rayos horizontales 0 y 9.
- **C:** ancho 3D reconstruido en **X horizontal del sistema A4**, entre **los mismos dos rayos que dieron los extremos en B**. Solo se calcula si ambos extremos fueron triangulados y superaron el control de reproyección. Nunca se extrapola un subconjunto al ancho total del aro.
- **A−B:** diferencia total entre el ancho del FIL y el contorno del aro visible proyectado sobre papel.
- **C−B:** efecto de perspectiva debido a Z, calculado sobre **los mismos extremos**.
- **A−C:** diferencia geométrica restante que **puede incluir panorámico, tipo de borde o superficies diferentes**; no se atribuye toda al panorámico.
- **Gradiente nasal/temporal Z:** calculado como `atan2(heightTemporal-heightNasal, separaciónX)` en sectores extremos cuando hay por lo menos **dos puntos triangulados por sector**; es pendiente local diagnóstica, sin confundir izquierda/derecha de imagen con OD/OI.

Las igualdades son **anchos**, no correspondencias FIL↔aro:

`A−B = (C−B) + (A−C)`

Archivo nuevo en cada ZIP PRECAL: `diagnostics/precal_fil_vs_aro_x_widths.json` y `diagnostics/precal_fil_vs_aro_x_widths.csv`. El manifiesto incorpora `precalFilFlatWidthMm`; cada `rimLeft`/`rimRight` incorpora `filVsAroXWidthComparison`. El Logcat emite `stage=PRECAL_FIL_VS_ARO_X`.

Los puntos triangulados que no incluyen los dos extremos del contorno se informan **solo** en `subsetPerspectiveAudit` con ancho B y C de ese **mismo subconjunto**; no se presentan como ancho completo ni se usan contra A. Si el FIL no se mide, A y sus diferencias quedan nulos; si falta un extremo 3D, C, C−B y A−C quedan nulos explícitamente. Se preservan A−B y todos los controles disponibles. La ausencia de validación de la cara interior mantiene `metricAuthority=false`.

La sesión VIDEO3D se exporta una vez terminado el trazado FIL y obtenido A, en vez de exportarse anticipadamente al tomar la foto frontal. Si no se consigue una foto frontal válida se exporta el vídeo con A ausente, sin inventar ninguna medida.

**Prueba en Android pendiente:** ejecutar `./gradlew :app:testDebugUnitTest :app:assembleDebug` y capturar un nuevo ZIP. Los tests Robolectric añadidos cubren el cierre algebraico A/B/C, ausencia de extremos, ausencia de FIL y no extrapolación del 3D parcial.
