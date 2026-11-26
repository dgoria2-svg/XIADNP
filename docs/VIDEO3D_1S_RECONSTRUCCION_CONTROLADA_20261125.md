# Video3D controlado (Precal + Face) — experimento, NO medición oficial

## Captura
- Se conserva el disparo fotográfico de alta resolución y su FIL/OMA originales. El video no introduce decisiones métricas en el pipeline de producción.
- Ambas rutas mantienen linterna LED CONTINUA con encendido confirmado, estabilización de 120 ms y apagado confirmado antes de la foto normal.
- **Precal solamente:** la ventana experimental pasa a hasta 2.200 ms / 56 fotogramas, muestreados con separación mínima de 40 ms, o termina antes si la guía verifica el movimiento. Watchdog de grabación de 3.400 ms. **Face no cambia:** sigue en 1.000 ms / 36 fotogramas con watchdog de 1.400 ms.
- En Precal la guía requiere una traslación lateral **real** a la derecha de 16 mm, no el movimiento aparente de un círculo: dos círculos concéntricos laterales detectados por Hough + cuatro cuadrados del A4 y `solvePnP` con referencia de 150 mm. El mínimo de 16 mm es solo un objetivo de guía experimental, NO una certificación de Z.
- La guía rechaza giro de cámara mayor a 4°, desplazamiento vertical mayor a 8 mm o cambio en distancia mayor a 18 mm; exige dos observaciones válidas consecutivas al alcanzar la meta. Si faltan marcadores o ambos círculos, no inventa una pose.
- Los dos círculos observados se muestran en la vista con un recorrido y un punto de avance. Ese avance utiliza milímetros de traslación PnP respecto al A4, **no píxeles desplazados** ni distancia física entre círculos.
- Si el barrido no alcanza la meta antes del límite, el resultado experimental queda `guidanceCompleted=false` en el ZIP, con razón y datos observados; la captura oficial sigue gobernada por su propio control independiente.
- Al terminar y confirmar que la linterna está apagada, el **autodisparo frontal** vuelve a pedir al usuario centrar el círculo de 100 mm. No utiliza la antigua condición de alineación previa al desplazamiento.
- La latencia física de apagado puede superar el tiempo del watchdog, que se cancela al solicitar el apagado; las fotos con flash quedan bloqueadas hasta confirmar `TORCH_OFF`.

## Datos de cámara y fotogramas
- CameraX ImageAnalysis: sensor timestamp ns, uptime ms, rotación, dimensiones, K transformada de sensor a buffer (cuando está disponible y validada).
- Por fotograma, archivo ZIP: `frames/NN.pgm` — luminancia Y sin pérdidas; `rgb/NN.jpg` — color real procedente de planos Y/U/V originales, codificado después de fotografiar.
- Tras adquisición (en un hilo de exportación, no dentro del analyzer): `edges/NN.png` (Canny de datos observados), `gradient/NN.png` (magnitud Scharr tras CLAHE) y `orientation/NN.png` (dirección de gradiente, solo donde existe borde). No hay contornos inventados ni interpolación de zonas sin evidencia.
- `manifest.json` contiene `evidenceReconstruction`, `edgeAudit`, `markerPoseAudit`, reconstrucción/diagnóstico y razones de rechazo. En Precal además se registra `precalGuidedLateralMotion`, incluyendo ambos círculos por muestra, deltas de cámara en mm, rotación, gates y razón final.

## Precal: Z respecto del plano A4
- Detector independiente de los cuatro cuadrados impresos; NO exige encontrar el círculo de 100 mm para el análisis experimental de pose. La fotografía oficial mantiene sus validaciones existentes.
- `solvePnP` por fotograma con referencia plana de 150 mm e intrínsecas disponibles; reproyección <=1.5 px.
- Elegir automáticamente dos poses con mayor base transversal de entre las realmente recibidas. Tercera pose retenida para verificación independiente.
- Seguir candidatos de borde del aro con LK de ida/vuelta, triangular con OpenCV y reproyectar a la tercera vista.
- Control con puntos del papel (Z esperado 0 mm). Rechazar Z si faltan poses, correspondencias, control, o si incertidumbre estimada es mayor que 2 mm.
- El resultado es **solo diagnóstico**; ni `metricAccepted=true` experimental autoriza por sí solo cambios de FIL/px-mm.

## Face: evidencia temporal respecto de iris
- Cada MediaPipe observation registra timestamp del sensor de su fotograma, pupilas, iris, yaw/pitch/roll y Z relativo.
- Registrar K por ImageProxy cuando sea válida (zoom 1, skew 0, matriz sensor-buffer compatible).
- Seguir puntos reales de EdgeMap en la zona del aro; evaluar residuo frente a movimiento rígido aproximado de la referencia interpupilar.
- No calcular Z absoluto de armazón por triangulación con una sola referencia facial: la traslación de cámara y el movimiento de cabeza no están separados. El informe indicará `NO_METRIC_Z` hasta obtener nueva evidencia.

## Resultado histórico (3 videos iniciales, antes de estos cambios)
- 88/88 fotogramas Precal con cuatro marcadores recuperados por un detector de cuadrados independiente.
- Base lateral efectiva ~3.52 / 8.47 / 10.42 mm; sigma geométrica orientativa de profundidad ~12.49 / 5.19 / 4.30 mm con 0.4 px de error de correspondencia supuesto.
- La profundidad recuperada no fue suficientemente repetible frente a un plano de control. Conclusión: esos videos NO soportan corrección milimétrica del FIL.
- La iluminación continua puede mejorar la evidencia del borde, pero no elimina por sí sola el límite geométrico por paralaje insuficiente.

## Protección del resultado
- `VIDEO3D_CONTROL3250`, `VIDEO3D_LIGHT3250`, `PRECAL_LATERAL_GUIDE3250` y `VIDEO3D_RECON3250` en Logcat.
- ZIPs: Descargas/DNPxIA/Video3D.
- Branch `experiment/video3d-dual-1s-20261125`.
- Rama congelada V5 `release/precal-dnp-v5-1.0.4-frozen-20261124` no modificada.
- Cambios solo en rama experimental y solo en el recorrido de Precal; la UI compartida está apagada por defecto en Face. **No se ha verificado aún la compilación Android ni la respuesta física al movimiento**; es obligatorio `:app:assembleDebug` + prueba de dispositivo antes de cualquier promoción.
