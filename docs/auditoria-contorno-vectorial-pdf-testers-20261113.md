# Auditoría de tres PDF reales de testers — 13/11/2026

Material revisado localmente: `2_DNP.pdf`, `123_DNP.pdf`, `100_DNP.pdf`.
**No se publican ni versionan los PDF originales ni datos de pacientes en el repositorio.**

## Hallazgo reproducible

Cada archivo es un A4 con **dos trazados vectoriales de 800 segmentos**.
La geometría OD y OI es un espejo exacto en la página, no dos armazones distintos.
Los cambios bruscos están en los segmentos vectoriales; no son defectos de rasterizado ni de antialiasing.

| PDF | Máximo giro local observado | Candidato de excursión (índices vectoriales) | Desviación estimada |
|---|---:|---|---:|
| 2_DNP | 42,8° | 580–592 | 0,71 mm |
| 123_DNP | 41,8° | 160–168 | 0,30 mm |
| 100_DNP | 43,6° | 30–42 | 0,68 mm |

**Importante:** en `100_DNP.pdf` se observa un segundo quiebre alrededor del
índice 53 que el detector geométrico actual NO selecciona. Por ello el spline
NO está validado como corrección completa de todos los defectos.

La simulación aplicada a los contornos PDF utiliza su resolución geométrica
física (72 puntos / 25,4 mm), reproduce las ventanas/tolerancias del
`ContourEvolutionSpline3250` y clasifica excursiones candidatas. **No**
reemplaza una ejecución Kotlin sobre el RGB, EdgeMap y Sobel originales,
ni confirma que todos los segmentos etiquetados sean físicamente falsos.

## Implicaciones de integración
1. La causa debe investigarse en la primera captura FIL (Precal Demolens
   incorporado a XIADNP), no en el exportador PDF.
2. El PDF debe mantener escala 1:1 sin "alisar" el FIL ni recalcular medidas.
3. Mantener spline habilitado sólo en debug. En release, las métricas y el
   FIL oficial siguen siendo los originales.
4. Para aprobar el corrector, contrastar en fotografía A4 por sector:
   primer hit exterior, amplitud/polaridad Sobel, gradiente, polilínea
   original, tangentes y spline propuesto, con conservación de BOX/FED.
5. Comparar al menos cinco capturas repetidas del mismo armazón; registrar
   cuantitativamente los segmentos intervenidos y los omitidos.
