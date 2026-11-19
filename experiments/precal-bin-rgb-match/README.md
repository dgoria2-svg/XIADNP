# Experimento aislado — binario Precal ↔ RGB Face (19-11-2026)

## Base verificada

Rama de origen: `fix/play-portrait-optional-v4-20261119` (V4 enviada a revisión).
Orquestador: `app/src/main/java/com/dg/precaldnp/ui/DnpFacePipeline3250.kt`.
Matcher: `app/src/main/java/com/dg/precaldnp/ui/WorkMaskPrecalMatch3250.kt`.
Entradas confirmadas en `runOnRoi3250`:
- `WorkMaskRoiInput3250`: recorte RGB Face.
- `OpenCvWorkMaskAudit3250.buildOnRoi3250(...)`: evidencia de máscara de trabajo.
- `WorkMaskRgbEvidence3250.build3250(...)`: evidencia de imagen real.
- `template3250(prior,flatVisibleFil3250)`: FIL plano Precal, mismo usado para representación.
- `PupilSearchRoi3250.Layout3250`: ROI inicial construido con pupilas.

## Hipótesis

El FIL binario/plano Precal es la forma *conocida*. El RGB Face es la observación. No comparar dos binarios oficiales ni generar un nuevo FIL. Registrar la forma conocida en la imagen mediante una transformación explícita, partiendo del prior de WorkMatch.

## Límites de la prueba

1. No modificar V4, `main`, ni el matcher de producción.
2. La prueba no modifica resultados, `accepted3250`, medidas en mm, FIL OMA, escala ni geometría manual.
3. No agregar fallback silencioso.
4. Primera línea base: registro geométrico de una plantilla conocida sobre gradientes RGB, con búsqueda acotada y *overlay*; no requiere inferencia de nube.
5. Segundo candidato: Deep Template Matching (Gao et al., 2024), únicamente después de evaluar la línea base y comprobar licencias/dependencias. Firebase ML solo serviría para distribuir el TFLite resultante si lo hubiera.
6. No usar fotos de pacientes en servicios remotos sin consentimiento y configuración explícitos.

## Contrato experimental de entrada

- Plantilla binaria Precal **real** y sus vértices: sin reescalar a dimensiones arbitrarias.
- Imagen RGB Face **real**: crop + metadatos exactos (coordenadas ROI ↔ global).
- Pose/prior y transformación de escala originales de la corrida, sin promediar ojos.
- Evidencia WorkMask, si se usa, como restricción de región, no como geometría oficial.

## Contrato experimental de salida

- `candidatePose`: traslación X/Y, rotación y escala declarada (sin escala anisotrópica automática).
- `support`: porcentaje de muestras con señal compatible y sectorización TOP/BOTTOM/NASAL/TEMPORAL.
- `residual`: error por vértice/sector y cobertura del ROI.
- `status`: `CANDIDATE`, `NO_MATCH` o `INVALID_INPUT`; NUNCA `OFFICIAL_VALID`.
- Imagen RGB original con el FIL transformado y mapa visual de evidencia.
- Tiempo de cómputo; identificador de captura, fuente de escala y configuración reproducible.

## Criterio para avanzar

Comparar sobre el mismo conjunto de capturas reales V4 (aro metálico, negro, translúcido, ceja próxima, reflejos): matcher V4 vs método geométrico vs eventual red neuronal. Medir error frente a una referencia física independiente, repetibilidad, tasa de fallos, falsos positivos y CPU/RAM en teléfono económico. Si no mejora mediblemente, no integrar.

## Pendiente antes de implementar

Extraer las entradas como archivos reproducibles o crear un exportador **solo DEBUG** en esta rama. Validar la equivalencia exacta de coordenadas con `WorkMaskPrecalMatch3250`. Implementar el banco geométrico fuera del runtime y ejecutar casos negativos (sin aro, FIL equivocado, reflejo intenso). Nunca enviar a Play Store este experimento sin aceptación explícita.
