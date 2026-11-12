# Contrato comercial Precal DNP — 12/11/2026

## Precios definidos

| Suscripción | Mensual | Anual | Descuento anual |
| --- | ---: | ---: | ---: |
| Precal | USD 5 | USD 48 | 20 % sobre USD 60 |
| Precal + Face/DNP + envío a laboratorio | USD 15 | USD 90 | 50 % sobre USD 180 |

El plan completo **incluye Precal**. Nunca deben cobrarse simultáneamente ambos planes.
Los importes para compradores son los precios localizados e impuestos mostrados por Google Play.
No usar textos estáticos como autoridad de un cobro.

## Prueba por uso (NO por días)

- Cinco resultados Precal + cinco resultados DNP, contadores independientes.
- Una medición Precal se consume cuando ResultsPrecal muestra métricas calculadas válidas.
- Una medición DNP se consume cuando Results muestra métricas válidas.
- Recorrer Precal y DNP con el mismo trabajo consume uno de cada uno.
- Reabrir/rotar/ajustar/compartir el mismo resultado no vuelve a descontar.
- Capturas fallidas, vistas vacías o sin métricas no consumen usos.
- No hay prueba adicional por tiempo. No pedir tarjeta para los diez usos iniciales.
- Si el cupo se agotó, el usuario debe poder elegir el plan y restaurar su compra.

## Estado técnico real

- Android: `PlayBilling3250` contiene mecanismos de compra, restauración y ACK, pero aún no
  está integrado en pantalla de planes ni en control de acceso de Results.
- Prueba: `PrecalTrialUsage3250` registra localmente los dos tipos sin bloquear la medición,
  con huellas SHA-256 de evidencias de captura y sin datos de paciente. **Solo staging**:
  se borra si el usuario elimina datos de app / reinstala.
- Producción: requiere cuenta autenticada, cuota persistente y atómica en servidor,
  validación de tokens con Google Play Developer API y seguimiento de renovaciones,
  cancelaciones y cambios de plan. No activar paywall antes de esos requisitos.
- Precal DNP tiene un `applicationId` diferente de Precal Demolens; sus suscripciones
  son independientes. Requiere productos y planes base en Play Console del paquete correcto.
- Los identificadores de producto y plan base se deben confirmar con Play Console
  antes de conectarlos; no se asumen IDs existentes.
- Al pasar del plan Precal al completo, usar reemplazo de suscripción de Google Play,
  **no iniciar dos contratos distintos**.

## Medición del embudo (publicidad / consumo)

`PrecalAnalytics3250` registra **eventos anónimos**, sin foto, receta, medidas, FIL,
nombre de paciente, número de trabajo ni datos de pago:

- `pantalla_abierta`: creación de actividad (no recreación por rotación).
- `pantalla_vista`: actividad que gana foco (incluye revisitas).
- `plantilla_pdf_abierta`, `plantilla_pdf_compartida`.
- `precal_resultado_visible`, `uso_precal_registrado`, `precal_guardar_intento`,
  `precal_compartir_intento`.
- `face_iniciar_intento`, `dnp_resultado_visible`, `uso_dnp_registrado`.
- `box_ajuste_abierto`, `laboratorio_abierto`, `dnp_compartir_intento`,
  `compartir_abierto`.

`compartir_abierto` significa selector de Android abierto; **no** entrega confirmada.
Las métricas permitirán conocer pasos de abandono antes de medir efectividad publicitaria.

**Pendiente real:** Firebase todavía no está configurado para `com.dg.precaldnp`.
No copiar `google-services.json` de Precal Demolens; es otro paquete Firebase.
Hasta configurarlo, los eventos se registran de forma explícita solo en Logcat:
`PRECAL_ANALYTICS3250` y `TRIAL_USAGE3250`.
Cuando exista configuración propia de Firebase se podrá comprobar DebugView,
retención y conversiones reales. Documentar tratamiento de datos y consentimiento
cuando corresponda antes de publicar.
