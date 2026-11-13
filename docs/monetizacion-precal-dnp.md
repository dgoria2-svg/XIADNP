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

- Android: `PlansActivity3250` ahora muestra dos suscripciones y cuatro opciones de
  precio, consulta `ProductDetails` mediante Google Play Billing 9.1.0 y presenta
  las cifras reales/locales si los cuatro planes básicos existen; si no, indica
  explícitamente que no están configurados y muestra solo USD de referencia.
- `PlayBilling3250` tiene utilidades de compra/restauración/ACK, pero no se usa
  para contratar todavía. **ATENCIÓN:** el ACK local actual no valida el
  token contra Google Play Developer API. No se debe conectar como fuente
  de autoridad comercial hasta sustituirlo por verificación y ACK seguros
  del lado servidor. No otorgar acceso basándose solo en `PurchaseState`.
- `WelcomeActivity` tiene botón `Planes y usos`; no hay checkout activo.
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

**Estado actualizado (13/11/2026):** existen recursos Firebase separados
para produccion `com.dg.precaldnp` y debug `com.dg.precaldnp.uitest`,
ambos bajo el proyecto propio `precaldnp`. `App.onCreate()` intenta
`FirebaseApp.initializeApp` antes de registrar los eventos y expone
`PRECAL_FIREBASE3250 initConfigured` en Logcat. La documentacion
oficial permite generar manualmente recursos equivalentes a google-services
cuando no se aplica su plugin Gradle.

**NO validado aun:** recepcion de eventos en Firebase DebugView de cada
paquete, correspondencia correcta con el flujo del usuario, retencion,
consentimiento / Data Safety. `initConfigured=true` no demuestra que un
evento haya llegado a Firebase.
Sin Firebase configurado, los eventos quedan registrados en
`PRECAL_ANALYTICS3250` de Logcat y no deben marcarse como enviados.
La instalacion de este SDK no activa cobros, Firestore ni cuotas remotas.

## Productos previstos en Google Play Console

Crear en la aplicación **com.dg.precaldnp** (no en Precal Demolens):

| Producto de suscripción propuesto | Plan básico | Renovación | USD referencia |
| --- | --- | --- | ---: |
| `precaldnp_precal` | `monthly` | P1M | 5 |
| `precaldnp_precal` | `annual` | P1Y | 48 |
| `precaldnp_completo` | `monthly` | P1M | 15 |
| `precaldnp_completo` | `annual` | P1Y | 90 |

No crear ninguna oferta de **7 días gratuitos**; la política acordada son
5 resultados Precal y 5 DNP, sin tarjeta, contados en la app / backend.
Las divisas y tributos reales se fijan en Play Console por región; los USD
de la pantalla son orientativos hasta consultar `ProductDetails`.
Los IDs son nuevos y propuestos: para activarlos se deben crear **exactamente**
con esos nombres o adaptar `PlansCatalog3250` a los IDs existentes verificados.

## Pruebas de la pantalla de planes

1. Desde Inicio, abrir `Planes y usos`: aparecen los contadores 5/5 y 5/5
   en una instalación nueva. Reabrir no los altera.
2. Llegar a Results Precal válido: resta un Precal. Llegar a Results DNP:
   resta un DNP. Reabrir el mismo trabajo no resta otro.
3. Tocar cualquiera de los cuatro importes: se registra el intento
   `plan_seleccionado` con producto/periodo; muestra explícitamente que
   comprar aún no está disponible y **no se factura**.
4. En Google Play internal testing con la app real `com.dg.precaldnp`,
   confirmar que se reciben 4 precios desde las ofertas sin `offerId`
   y con plan base `monthly` / `annual`. La APK de testers
   `com.dg.precaldnp.uitest` puede no encontrar esas suscripciones.
5. En Firebase con configuración propia de DNP, comprobar
   `planes_abiertos`, `planes_play_consultados`, `plan_seleccionado`.
6. No habilitar checkout o bloqueo hasta disponer de usuario autenticado,
   cuota atómica en servidor y validación de tokens / cambios de plan
   con la Google Play Developer API. 

## Candidata unificada (sin habilitar cobros)

- Rama: `integration/precaldnp-unificada-limpia-20261113`.
- Pipeline facial: 1.321 lineas, codigo limpio identificado por SHA de blob.
- PDF / OMA: exportador conserva FIL 1:1 y usa separacion original y puentes nominal / fisico independientes; pedido de laboratorio usa el mismo snapshot final.
- Corrector FIL: `ContourEvolutionSpline3250` se aplica solo en **debug**; release hace auditoria de candidata sin modificar la geometria.
- Billing: `PlansActivity3250` consulta `ProductDetails`, pero el checkout y el paywall siguen deshabilitados. No confundir pantalla de planes con suscripcion funcional.
- Autoridad pendiente: usuario/identidad, cuota persistente, Google Play Developer API `purchases.subscriptionsv2.get`, verificacion de token unico, ACK desde backend y RTDN. No almacenar tokens ni credenciales de servicio dentro de Android.
- CI: un `BUILD SUCCESSFUL` de compilacion NO certifica la exactitud optica, la recepcion de eventos, ni los cobros. Las regresiones previas reportaron 14 fallos de 204 tests; no habilitar release hasta clasificarlos y cerrarlos.
