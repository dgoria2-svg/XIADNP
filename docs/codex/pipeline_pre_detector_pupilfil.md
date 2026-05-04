Objetivo:

Auditar y refactorizar solo el pipeline previo a RimDetectorBlock3250.



No tocar:

\- RimDetectorBlock3250

\- ArcFit

\- métricas finales

\- UI

\- package/applicationId



Foco:

DnpFacePipeline3250.measureArcFitOnlyCore3250 hasta la llamada a detectFitAndRefine3250.



Problema actual:

El FIL entra demasiado temprano y contamina el edgeMap. La polyline del edgeMap está subutilizada como debug. Se quiere preparar una arquitectura nueva:



landmarks globales

→ ROI por ojo

→ edgeMap ROI sin FIL

→ polylines ROI

→ PupilFIL radial desde pupila

→ estimación robusta centerX + hboxPx

→ escala por HBOX

→ recién ahí entrar con FIL como validación geométrica



Primera tarea:

Hacer una evaluación global de inconsistencias antes del detector y proponer cambios mínimos, por commits pequeños, sin romper compilación.



Reglas:

\- No borrar lógica vieja todavía si no es necesario.

\- No cambiar comportamiento final salvo aislamiento de evidencia.

\- Agregar logs claros.

\- Todo nuevo debe tener sufijo 3250.

\- Mantener coordenadas explícitas: global, roi-local, pupil-local.

