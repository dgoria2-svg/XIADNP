# Precal–RGB normalizado: plan de implementación

Objetivo aprobado en la conversación: FIL encajado en Precal, eje 0–180 por ojo, puente/midline para X, Y y giro residual contra RGB. La composición blanca+celeste es la única entrada de polilíneas del experimento y conserva V8, V9, V10 y resultados.

## Contrato
- Base remota: integration/jugoprex-precal-20261023, 60a0198.
- Rama: experiment/precal-rgb-normalized-vertex-20261024.
- Reflejo INTERNAL→FRONTAL una vez; geometría OD–puente–OI conservada.
- Normalización común reversible del recorte, máscaras y referencias. Registrar los ejes particulares sin girar cada ojo independientemente.
- Escala bloqueada durante el ajuste. Guiar X por puente/midline; buscar Y y giro común.
- Componer binarios observados de Precal y RGB, conservar procedencia y los huecos de los radiales. Nunca rasterizar FIL para fabricar evidencia.
- Rechazar registro ausente; no sustituir silenciosamente por RGB legacy.
- Conservar algoritmos V8/V9/V10 y la conversión final Z/2Z existente; exponer sus aplicaciones para evaluar en captura real.
- Z de MediaPipe no es métrico: mostrar el proxy iris–puente en mm estimados con su escala y origen, factor adimensional aparte, y distancia al vértice como no medida hasta disponer de referencia córnea–lente. No afirmar precisión clínica.

## Tareas
1. [x] Normalización reversible, conservación del puente, espejo único y ejes particulares. Encaje FIL refinado y referencias normalizadas.
2. [x] Registro común puente/midline, búsqueda Y/giro; composición única alimentando V8/V9/V10. Rechazo explícito antes del camino legacy si falta composición.
3. [x] Modelo de Z con unidades, transporte Parcelable y visualización en resultados. Proxy estimado separado del vértice no medido.
4. [x] Compilación Kotlin Android y suite completa: 78 pruebas en 20 suites, cero fallos. Revisión independiente y correcciones de auditoría visual/coordenadas completadas. Commit destinado exclusivamente a la nueva rama.

## Validación en dispositivo pendiente
Repetir metal y acetato; comprobar ejes de Precal, puente, pupil line, Y/giro final y composición blanca+celeste, seguida de polilíneas V8/V9/V10 y resultado. Una mejora de score no prueba por sí sola el calce físico.
