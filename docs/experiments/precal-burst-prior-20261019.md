# Ensayo Precal: conservar el burst para aproximar la pose del aro

Base revisada: `fb164468e0133b7e3cfe4be0d3071a596a1bab5e` de `dgoria2-svg/XIADNP`.

Objetivo del ensayo: conocer mejor la presentación del armazón para aproximar su pose en la fotografía facial y reducir la búsqueda amplia contaminada por cejas, reflejos y otros bordes. Esta primera etapa conserva evidencia; todavía no reconstruye 3D ni modifica el ajuste facial.

## Qué cambia

En una aplicación con `FLAG_DEBUGGABLE`, cada burst de Precal genera un ZIP en `Descargas/DNPxIA/PrecalBurst`. Contiene `manifest.json` y `originals/shot_000.jpg`, etc. Los índices corresponden a los intentos originales; una captura fallida no renumera las demás. Los JPEG se copian byte por byte, conservando EXIF y orientación originales.

Antes de publicar el ZIP en Descargas se conserva una copia privada en `files/precal_burst_audit_3250`. Si falla la publicación pública, esa copia sigue disponible mediante Android Studio Device Explorer o `adb run-as`. Si falla también el archivo privado, se registra `saved=false`; no se presenta el guardado como exitoso. Las tomas no seleccionadas quedan en su subcarpeta de caché en ese caso; no son una copia permanente garantizada.

El manifiesto conserva datos de cámara al iniciar el burst, procedencia de los intrínsecos, marcadores, homografía, dimensiones, calidad, pose calculada por captura, motivo de rechazo y toma seleccionada. Los valores no finitos se escriben como `null`.

Los tiempos son de solicitud y callback, medidos con reloj de pared. No son timestamps del sensor. Los datos de cámara son una instantánea de características al comenzar; no son `CaptureResult` individuales.

La pose registrada es la del centro de la hoja respecto de la cámara, no la pose del armazón. Su matriz K corresponde al bitmap orientado/decodificado usado por el solver. Se guarda por separado la distorsión declarada por Android y la distorsión utilizada por el solver actual: este último recibe un vector vacío. El registro no corrige ni certifica esa calibración.

La elegibilidad, comparación de candidatas, trazado, escala, FIL y métricas conservan sus reglas anteriores. En release no se habilita este archivo desde `StillCaptureActivity`.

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
5. Compartir el ZIP completo. Comprobar número de originales, estados y `selected_index` antes de alinear las vistas por la hoja.

La existencia de cinco fotografías o un error de reproyección bajo no demuestra que haya paralaje suficiente ni una reconstrucción 3D válida. Esa comprobación es la siguiente etapa.
