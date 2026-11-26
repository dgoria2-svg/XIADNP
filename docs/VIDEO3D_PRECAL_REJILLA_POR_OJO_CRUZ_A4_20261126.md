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
