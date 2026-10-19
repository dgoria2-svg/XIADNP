# Ensayo Precal: captura a 30 cm y binarios del área ampliada

Base revisada: `fb164468e0133b7e3cfe4be0d3071a596a1bab5e` de `dgoria2-svg/XIADNP`.

Objetivo del ensayo: conocer mejor la presentación del armazón para aproximar su pose en la fotografía facial y reducir la búsqueda amplia contaminada por cejas, reflejos y otros bordes. Esta etapa conserva binarios de diagnóstico; todavía no reconstruye 3D ni modifica el ajuste facial.

## Qué cambia

En una aplicación con `FLAG_DEBUGGABLE`, cada burst de Precal genera un ZIP en `Descargas/DNPxIA/PrecalBurst`. Contiene `manifest.json` (esquema 2) y `binaries/shot_000.png`, etc. Los índices corresponden a los intentos originales; una captura fallida no renumera las demás. **No contiene fotografías JPEG.** Los PNG son imágenes de un canal con valores 0/255, sin pérdida. Una toma sin homografía utilizable queda identificada en el manifiesto con `binary_status=failed`; no se inventa ni sustituye su binario. `binary_count` y `binaries_complete` permiten comprobarlo.

Antes de publicar el ZIP en Descargas se conserva una copia privada en `files/precal_burst_audit_3250`. Si falla la publicación pública, esa copia sigue disponible mediante Android Studio Device Explorer o `adb run-as`. Si falla también el archivo privado, se registra `saved=false`; no se presenta el guardado como exitoso. Las tomas no seleccionadas quedan en su subcarpeta de caché en ese caso; también se retienen las fuentes cuyo binario falló aunque se publique un ZIP parcial; no son una copia permanente garantizada.

El manifiesto conserva datos de cámara al iniciar el burst, procedencia de los intrínsecos, marcadores, homografía, dimensiones, calidad, pose calculada por captura, motivo de rechazo y toma seleccionada. Los valores no finitos se escriben como `null`.

Los tiempos son de solicitud y callback, medidos con reloj de pared. No son timestamps del sensor. Los datos de cámara son una instantánea de características al comenzar; no son `CaptureResult` individuales.

La pose registrada es la del centro de la hoja respecto de la cámara, no la pose del armazón. Su matriz K corresponde al bitmap orientado/decodificado usado por el solver. Se guarda por separado la distorsión declarada por Android y la distorsión utilizada por el solver actual: este último recibe un vector vacío. El registro no corrige ni certifica esa calibración.

El radio objetivo de la guía se calcula ahora con distancia física de 300 mm (antes 250 mm); la misma guía sigue controlando la habilitación de captura. No es solamente un cambio de texto. El dato objetivo se guarda también en el manifiesto. La distancia sigue siendo aproximada según los intrínsecos disponibles.

El área de trabajo conserva la densidad de la homografía original y la prolonga hasta el límite inferior del recuadro del PDF: y=267 mm, incluyendo su medio trazo de 0,5 mm. También incluye sus lados x=15..195 mm. Un margen de 3 píxeles permite procesar el borde exterior del trazo con Sobel y coherencia. Con los targets actuales produce **2254 x 3265 px**, con origen (-47,0) respecto del rectificado de medición. Se aplica T*H, una traslación entera; no se encoge toda la hoja dentro del cuadrado anterior.

El cuadrado de medición de demolens sigue siendo 2160 x 2160 y no se sustituye por este lienzo. La elegibilidad, comparación de candidatas, trazado, escala, FIL y métricas conservan sus reglas anteriores. En release no se habilita este archivo desde `StillCaptureActivity`.

El binario reutiliza el núcleo gris real de `EdgeMapBuilder3250`: Sobel 3x3, P99.8, weak=30/strong=85, coherencia 5x5 con dos vecinos, tolerancia de 35 grados y exclusión final de gray>=245. La normalización se calcula en el área ampliada, por lo que su recorte central no tiene por qué coincidir con el binario de la ROI anterior. No se añadió Canny ni morfología de bordes. Se erosiona únicamente la máscara de cobertura para que el borde artificial de la fotografía no se convierta en evidencia.

Los cinco binarios se generan secuencialmente después de liberar las geometrías no elegidas, decodificando una foto por vez y liberándola antes de ejecutar Sobel. Se retiraron dos buffers gx/gy que el núcleo asignaba pero nunca leía; las operaciones y parámetros de borde no cambian.

`work_area` registra dimensiones, origen, homografía, polígono de cobertura, fracción observada y `frame_box_fully_observed`. Fuera de la captura el binario vale 0: eso no significa ausencia de material. Abrir un lienzo mayor no recupera la información que no se fotografió.

## Hoja recibida: precal_dnpxia_a4_100mm(3).pdf

Medidas extraídas de los vectores del PDF, redondeadas al diseño nominal; no son una verificación de una impresión física:

| Referencia | Geometría del PDF | Uso actual |
| --- | --- | --- |
| Página | A4, 210 x 297 mm | Soporte físico |
| Cuatro marcadores | Cuadrados exteriores de unos 20 mm | Centros para homografía y pose |
| Separación entre centros | 150 mm horizontal y vertical | Coincide con `MARKER_SPAN_MM` |
| Círculo central | Diámetro nominal 100 mm | Autoridad de escala del rectificador |
| Barra | Longitud nominal 100 mm | Control manual de impresión; detector actual la ignora |
| Rectángulo inferior | 180 x 80 mm | No es referencia del solver de pose actual |

Conservar esta hoja para el primer ensayo. El identificador de plantilla del código menciona círculos laterales que no están en este PDF, pero el contrato actual declara que los ignora. No hace falta agregarlos para este registro de datos. No cambiar tamaño/posición de los cuatro marcadores ni el círculo antes de obtener el primer paquete.

Si después faltan correspondencias estables cerca del armazón, evaluar referencias adicionales con coordenadas conocidas en la zona inferior, fuera de sus bordes y de las patillas. Los cuatro marcadores actuales son visualmente iguales: cualquier cambio para identificar su orientación deberá comprobarse contra el detector antes de distribuir otra plantilla.

## Verificación y primera captura

1. Ejecutar `./gradlew :app:testDebugUnitTest :app:assembleDebug` (Windows: `./gradlew.bat`).
2. Instalar/ejecutar debug, colocar hoja, armazón y demolens inmóviles.
3. Hacer una captura normal de Precal. Para investigar profundidad, el teléfono necesita un pequeño desplazamiento suave entre vistas, manteniendo visibles las cuatro marcas; no se ha añadido un guiado nuevo a la pantalla.
4. Revisar `Descargas/DNPxIA/PrecalBurst` y el log `PRECAL_BURST_ARCHIVE3250`.
5. Compartir el ZIP completo. Comprobar `binary_count`, `binaries_complete`, estados, `selected_index` y cobertura del recuadro. La nueva guía busca 30 cm; mantener el aro completo dentro de la foto.

La existencia de cinco binarios o un error de reproyección bajo no demuestra que haya paralaje suficiente ni una reconstrucción 3D válida. Esa comprobación es la siguiente etapa.


## Verificación de este cambio

- Tests JVM: contrato ZIP sin JPEG, preservación de índices y bytes PNG, errores de publicación; límites del PDF y composición proyectiva T*H.
- Replay de las cinco fotos originales del burst recibido (captura anterior, aproximadamente 26 cm), usando sus H registradas y el núcleo Kotlin extraído del código real. No representa una nueva toma a 30 cm ni un volcado Android.
- Comparación byte a byte del núcleo anterior y el nuevo sobre el área ampliada, incluyendo la misma máscara de cobertura.
- La validación óptica de la captura a 30 cm requiere una nueva toma en el teléfono.
