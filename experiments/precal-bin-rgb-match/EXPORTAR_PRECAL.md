# Exportación manual de binarios Precal — experimento MatchNet

**Únicamente rama experimental** `experiment/precal-bin-rgb-template-match-20261119`; no integra cambios en la versión V4 enviada a Play Store.

## Utilización
1. Compilar e instalar la variante de prueba.
2. Realizar una captura normal de Precal hasta su pantalla de resultados.
3. Pulsar **Exportar binarios Precal (ZIP)**.
4. Seleccionar el destino de compartir (Archivos, correo propio, etc.).
5. Subir el ZIP obtenido a la conversación de investigación.

No se pide número de orden para este botón. No hay envío automático, conexión a Firebase ni modificación del FIL.

## Contenido del ZIP
- `precal_cross_veto.png`: binario Precal normalizado usado como prior principal.
- `precal_raw.png`: binario antes de veto cruz/marco (normalizado).
- `precal_front_band.png`: selección observada usada como banda Precal.
- `precal_pose_fit.png`: máscara estrecha para ajuste de pose, si existe.
- `precal_excluded.png`: píxeles excluidos, si existe.
- `metadata.json`: tamaño, px/mm de referencia, normalización, puente y puntos de plantilla.

Los PNG son archivos existentes, copiados byte por byte desde los URI internos de `PrecalFrontalPrior3250`: no se vuelven a calcular, reescalar ni transformar. Los metadatos incluyen solo geometría óptica; no se exporta JPEG/RGB de rostro, nombre, número de orden ni receta.

## Comprobaciones para QA
- El menú de compartir debe abrirse solo con acción explícita.
- El ZIP debe contener imágenes PNG decodificables y `metadata.json`.
- La dimensión de cada PNG debe coincidir con `width_px`/`height_px`.
- Confirmar que se pueden leer los URI de prior del mismo proceso.
- Ante URI ausente/error de lectura, informar error, no exportar ZIP parcial.
- La salida OMA/FIL, los datos DNP y WorkMatch no cambian.

## Estado
Código agregado al repositorio, todavía **sin build Android verificado ni prueba en dispositivo**. No tratar como APK compilado ni como Play Store release.
