# Integración PrecalDNP desde pipeline limpio — 13/11/2026

## Autoridad de base (NO negociable)
- Rama de origen: `cleanup/produccion-sin-dibujos-diagnostico-20261110`.
- `DnpFacePipeline3250.kt`: **1.321 líneas**, blob Git `b2295579c5a74fcc80aa02d8ab587a834d293f61`.
- Captura original FIL: conservar `PrecalDemolensTracer3250` y `PrecalDemolensSignedEdge3250`; modificar solo por pruebas y control de regresiones.
- Nunca fusionar completamente las ramas `release/congelado-produccion-20261110`, `feature/precaldnp-labs-oma-pdf-20261112` o `feature/precaldnp-firebase-release-20261112`, porque restaurarían el pipeline de ~7.000 líneas.
- No borrar ni cambiar módulos funcionales sin auditoría y prueba de su consumidor.
- No fallbacks silenciosos, no reescalado ni giro posterior del FIL por parte de módulos nuevos.
- `ContourEvolutionSpline3250` sigue siendo experimento, **no forma parte de esta base**.

## Orden de recuperación — integrar por componentes y demostrar su validez

| Fase | Recuperar desde | Alcance permitido | Evidencia antes de aceptar |
| --- | --- | --- | --- |
| 0 Base | cleanup/produccion-sin-dibujos-diagnostico-20261110 | Mantener código limpio y fijar checks | Hash del pipeline, compilación, tests |
| 1 FIL | experiment/precal-jugoprex-capture-visual-fast-20261111 | Sólo cambios necesarios de primera captura A4 y rectificación | Fotos A4, px/mm estable, 800 puntos, BOX/FED, logs |
| 2 Resultados | feature/precaldnp-labs-oma-pdf-20261112 | UI, laboratorios, PDF/OMA, idiomas y assets; sin cambio de detección | FIL vs PDF 1:1, monocular, pruebas de exportación |
| 3 Firebase | feature/precaldnp-firebase-release-20261112 | Configuración real por paquete, inicialización y eventos anónimos | Logcat y DebugView real por build variant; sin datos sensibles |
| 4 Comercial | feature/precaldnp-firebase-release-20261112 | Planes, 5+5 usos y Billing | IDs Play Console, compra y restauración sólo tras validación backend |
| 5 Release | Rama de integración ya validada | Permisos, versión, seguridad y compilación final | CI verde, APK/AAB instalado, flujo completo en dispositivo |

## Firebase: pendiente hasta prueba de extremo a extremo
- Verificar proyecto Firebase, `google_app_id` para **`com.dg.precaldnp`** y para depuración **`com.dg.precaldnp.uitest`**, sin confundirlos con Demolens.
- Comprobar si el paquete de Google Play usa correctamente la configuración `release`, y que los eventos llegan a DebugView en los dos paquetes.
- Alinear eventos de pantalla y embudo con las acciones reales, no confundir selector de compartir con envío logrado.
- Excluir imágenes, recetas, medidas DNP, FIL, trabajos, compras y datos personales de eventos.
- No afirmar integración terminada por existir XML y dependencia de Firebase.

## Comercial: pendiente antes del paywall
- La app actual sólo consulta productos y muestra precios; `PlansActivity3250` no inicia compra.
- `PrecalTrialUsage3250` utiliza almacenamiento local: no es contador de acceso seguro.
- Se necesita identidad, cuota persistente en backend, verificación de token con Play Developer API, ACK seguro, restauración y renovación/cancelación.
- No activar cobros ni bloqueo mientras esto falte.

## Validación física mínima
1. Captura de patrón A4, escala y FIL de 800 puntos.
2. Repetibilidad en armazones de metal y acetato y contraste con referencia.
3. Precal DNP: monocular, pose, DNP/altura/puente/z y BOX, sin regresiones.
4. Exportación FIL, OMA, PDF 1:1 y resultado con recorte por ojo.
5. Pantallas, idiomas, permisos, reintento, cierre, consumo de recursos.
6. Eventos reales y seguridad comercial; instalación independiente de debug.
7. Evidencia y logs auditables por commit y APK; no señalar `BUILD SUCCESSFUL` sin log.

## Estado actual (13/11/2026)
- Nueva rama creada desde el pipeline limpio.
- No se ha migrado todavía ninguno de los bloques posteriores de Firebase, pagos, laboratorios y PDF.
- No se ha confirmado ejecución de CI ni prueba óptica real en esta rama.
