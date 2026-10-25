# Investigación Z por captura y por ojo

Rama: `experiment/precal-rgb-normalized-vertex-20261024`.

## Contrato

- Una composición observada Precal–RGB y sus polilíneas oficiales; no se reconstruyen para Z.
- V8/V9 fijan la escala por ojo. V10 corrige la pose rígida.
- La pupila real habilita DNP para ese ojo. Sin pupila, DNP ausente. Un espejo no habilita métricas oculares.
- La búsqueda no exige dos pupilas. Usa la línea medida cuando ambas existen, las semillas ROI existentes en monocular y los centros separados de las cajas de captura cuando ninguna existe. Los centros son referencias de búsqueda; las banderas de pupila real permanecen falsas. El matcher observado y sus límites de aceptación no cambian.
- Las hipótesis nuevas por ojo son diagnósticas. La aritmética primaria existente no cambia.

## Captura de logs

```bash
adb logcat -v threadtime -s Z_RESEARCH3250:I > z-investigacion.txt
```

El identificador `capture` relaciona entrada, proyección, métricas automáticas, ajuste manual y Resultados. El ajuste manual reutiliza la misma entrada Z capturada; no exige otra captura.

| Fase | Evidencia |
|---|---|
| CAMERA_CONTEXT / LANDMARK_RAW | Tamaño del still, focal EXIF disponible, profundidad original, diámetros visuales, ausencia explícita de intrínsecos del still y referencia 3D del frente |
| CAPTURE / REFERENCES | Nariz, puente e iris Z; asignación visual→OD/OI; pupilas reales, semillas de búsqueda y midline; estimación técnica mm por ojo |
| PRECAL_PROJECTION | Factor común candidato y aplicado; motivo, escalas fuente/proyectada y procedencia de las referencias |
| PRIMARY_AUDIT / AUTO | Auditoría existente; factores común/por ojo, factor aplicado, bruto y variantes de DNP/puente, estado y fuente de cada métrica |
| MANUAL | Misma captura Z; cálculo desde la nueva geometría bruta, sin acumular correcciones |
| RESULTS / RESULTS_REPLAY | Entrada capturada, última comparación y números efectivamente transportados a Resultados |
| CAPTURE_ABORTED | Motivo del aborto existente, además de los logs de entrada que se hayan alcanzado |

## Unidades y límites de la hipótesis

`vertexTechnicalEstimateMm` se registra separadamente en `eye=OD` y `eye=OI`.

```
delta_signed_eye = bridgeZ - irisZ_eye
own_pxmm = own_iris_diameter_px / 11.7
signed_mm = delta_signed_eye * still_width_px / own_pxmm
vertexTechnicalEstimateMm = abs(signed_mm)
candidate_eye_factor = 1 + abs(delta_signed_eye)
```

Es una estimación técnica con Z relativa y escala nominal de iris: **iris–piel nasal**, no una medición de córnea–cara posterior de lente ni de frente–ojo 3D. El modelo aproximado está identificado en el log. No se rellena el campo de distancia óptica real `vertexDistanceMm3250` con esta estimación.

Cada ojo utiliza su propio diámetro. No se toma el del opuesto si falta. Un dato ausente, no finito o no asignable deja `NaN` y motivo explícito. Una entrada válida fuera del rango heredado de aplicación sigue visible en el diagnóstico; no se recorta ni aplica automáticamente. Un delta observado cero es distinto de una profundidad ausente.

El factor común diagnóstico usa la media de Z de ambos iris. Las variantes por ojo muestran la sensibilidad de DNP a cada delta. La conversión primaria mantiene el factor común existente y su rango autorizado, ahora con motivo de aplicación explícito. El puente común conserva la hipótesis `raw / (2*Z - 1)`. Un puente asimétrico por ojo queda **indefinido sin sus distancias nasales parciales**; no se fabrica una fórmula.

`rawMode=V10_BEFORE_POST_METRIC_Z` significa bruto antes de la conversión final de métricas. La composición puede haber utilizado ya Z en la proyección Precal. No representa una ejecución completa independiente sin Z.

## Ejemplo sintético, no datos de paciente

Still de 2000 px, ambos iris de 58.5 px, Z puente −0.025, iris visual izquierdo 0 e iris derecho 0.0125, izquierdo asignado a OD:

| Hipótesis | OD | OI |
|---|---:|---:|
| Estimación técnica mm | 10 | 15 |
| Factor por ojo | 1.025 | 1.0375 |
| DNP bruta mm | 32 | 31 |
| DNP con factor común 1.03125 | 33 | 31.96875 |
| DNP con factor propio | 32.8 | 32.1625 |

Si falta la pupila OI, todas las variantes diagnósticas de su DNP son `NaN`, aunque exista Z predicha. Se conserva la evidencia de profundidad con su procedencia.

La comprobación física en dispositivo y la calibración de esta hipótesis siguen pendientes. Las pruebas de software comprueban aritmética, procedencia, transporte y separación entre semillas de búsqueda y pupilas métricas.
