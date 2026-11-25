# Video3D controlado (Precal + Face) — experimento, NO medición oficial

## Captura
- Se conserva el disparo fotográfico de alta resolución y su FIL/OMA originales. El video no introduce decisiones métricas en el pipeline de producción.
- En ambas rutas: linterna LED CONTINUA, encendido confirmado, estabilización de 120 ms, captura de 1 segundo, apagado confirmado, y luego la captura fotográfica normal iluminada (Precal FLASH_ON; Face torch de la ráfaga).
- Corte de seguridad de linterna a los 1.400 ms. Un fallo se registra; no se acepta un video oscuro como equivalente.
- **No obligar al usuario a mover 30 mm**: se mide el pequeño movimiento existente. La base efectiva y el error se registran, nunca se sustituyen por valores nominales.

## Datos de cámara y fotogramas
- CameraX ImageAnalysis: sensor timestamp ns, uptime ms, rotación, dimensiones, K transformada de sensor a buffer (cuando está disponible y validada).
- Por fotograma, archivo ZIP: `frames/NN.pgm` — luminancia Y sin pérdidas; `rgb/NN.jpg` — color real procedente de planos Y/U/V originales, codificado después de fotografiar.
- Tras adquisición (en un hilo de exportación, no dentro del analyzer): `edges/NN.png` (Canny de datos observados), `gradient/NN.png` (magnitud Scharr tras CLAHE) y `orientation/NN.png` (dirección de gradiente, solo donde existe borde). No hay contornos inventados ni interpolación de zonas sin evidencia.
- `manifest.json` contiene `evidenceReconstruction`, `edgeAudit`, `markerPoseAudit`, reconstrucción/diagnóstico y razones de rechazo.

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
- `VIDEO3D_CONTROL3250`, `VIDEO3D_LIGHT3250` y `VIDEO3D_RECON3250` en Logcat.
- ZIPs: Descargas/DNPxIA/Video3D.
- Branch `experiment/video3d-dual-1s-20261125`.
- Rama congelada V5 `release/precal-dnp-v5-1.0.4-frozen-20261124` no modificada.
- Sin GitHub Actions; compilar y verificar dispositivo con Android Studio antes de cualquier promoción.
