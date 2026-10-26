# Jugoprex Circle Calibration Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [x]`) syntax for tracking.

**Goal:** Sustituir Otsu del círculo central por el detector exacto de Jugoprex.

**Architecture:** Un cambio en TemplateGeometryRectifier3250. Copiar detector, barrido y conversión Mat→bytes del commit fuente, con los mismos tipos y parámetros. Mantener autoridad de escala y consumidor.

**Tech Stack:** Kotlin, OpenCV 4.13.0, Android, Gradle, JUnit/Robolectric.

**Spec:** docs/superpowers/specs/2026-10-26-jugoprex-circle-design.md

## Global Constraints

- Referencia exacta: precaldemolens/test-jugoprex b6fd50bc08e3db21deecd138fb1bf3b56f9fd3d9.
- Sin Otsu ni respaldo alternativo en la calibración del círculo.
- Sin modificación de flash, trazador, escala V8/V9, V10, Z o fuentes de polilíneas.

## Review Focus

- Imagen sin círculo: rechazo existente, no escala fabricada.
- Dos flancos: elegir el más cercano a Hough como Jugoprex, sin promediarlos.
- Cobertura parcial: contabilizar sólo rayos con evidencia.
- Valores atípicos: mediana y MAD del mismo barrido.
- Código muerto: retirar los auxiliares Otsu completos sin afectar marcadores.

### Task 1: Detector y prueba de procedencia

**Files:** Modify app/src/main/java/com/dg/precaldnp/vision/TemplateGeometryRectifier3250.kt. Create app/src/test/java/com/dg/precaldnp/vision/JugoprexCircleCalibration3250Test.kt.

**Interfaces:** Se conserva TemplateGeometryResult3250 y CircleRect3250. Los consumidores siguen usando pxPerMmUsed.

- [x] Verificar fallo del contrato de llamada: actualmente el círculo alcanza el detector Otsu en lugar del detector Jugoprex.
- [x] Agregar pruebas de presencia del detector sin Otsu, barrido por cercanía, ausencia, cobertura parcial y mediana robusta.
- [x] Sustituir detector y auxiliares; copiar sin cambios los tres métodos fuente y Sweep3250; agregar log de método fuera de los métodos copiados.
- [x] Comparar cuerpos copiados con el commit fuente y verificar que el resto del flujo métrico no cambió.
- [x] Ejecutar compileDebugKotlin y testDebugUnitTest completos; revisar toda falla.
- [x] Revisión independiente acotada; resolver hallazgos importantes y verificar de nuevo si cambia código.
- [x] Publicar sobre e2ac3ac con control de SHA esperado, conservando todos los archivos ajenos al cambio.

Verificación: compileDebugKotlin y testDebugUnitTest aprobados; 122 pruebas, 0 fallos, 0 errores, 0 omitidas. Revisión independiente sin hallazgos materiales. No se realizaron capturas ni pruebas físicas en dispositivo.
