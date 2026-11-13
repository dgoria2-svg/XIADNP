# DNPxIA — contrato de telemetría Firebase + Billing (fase posterior a testerv2)
Fecha: 2026-11-13

## Alcance y conservación
- BASE INMUTABLE: rama `testerv2` y respaldo `backup/testerv2-v1.0.1-code2-20261113`, versionCode 2 / versionName 1.0.1.
- Instrumentación aislada: `feature/testerv2-firebase-billing-funnel-20261113`, candidata versionCode 3 / versionName 1.0.2; no está publicada.
- No modificar algoritmos FIL, EdgeMap, Radial+XY, DNP, calibración, PDF ni OMA para obtener métricas.
- Los nombres de evento no contienen documentos, fotos, pacientes, recetas, valores DNP, coordenadas, JOB, números de trabajo, correos, tokens ni nombres de personas.
- NO iniciar compras, ACK ni conceder entitlement con estados de BillingClient. El checkout se mantiene bloqueado.

## Definiciones operativas: lo que cada evento prueba
| Pregunta | Evento/Fuente | Evidencia y límite |
|---|---|---|
| ¿Cuántos instalan? | `first_open` de GA4 | Primera apertura por instancia; no equivale necesariamente a instalaciones Play |
| ¿Cuántos usan cada día? | `session_start`, usuarios activos de GA4 | Usuarios seudónimos; no nombres |
| ¿Cuántos abren portada? | `inicio_abierto`, `pantalla_vista` | Portada mostrada; vistas repetidas no son usuarios únicos |
| ¿Cuántos comienzan medición? | `inicio_precal_tocado`, `precal_pantalla_captura`, `precal_captura_iniciada` | Intención, pantalla, obturador |
| ¿Qué falló antes de medir? | `precal_grupo_fallido`, `precal_medicion_fallida` | Fases FIL_OFF, FRONT_ON, geometría, escala o trazado |
| ¿Cuántos miden Precal? | `precal_medicion_ok`, `precal_resultado_visible` | Contorno calculado y resultado presentado |
| ¿Guardan FIL? | `precal_fil_guardado` con estado ok/fallo | Archivo creado localmente |
| ¿Comparten Precal? | `precal_compartir_intento` (legado), `precal_compartir_selector` | Selector Android abierto; NO garantiza que el destino haya recibido el FIL |
| ¿Entran en DNP? | `face_iniciar_intento` (legado), `dnp_pantalla_captura` | Navegación e inicio |
| ¿Miden DNP? | `dnp_captura_iniciada`, `dnp_medicion_ok`, `dnp_medicion_fallida`, `dnp_resultado_visible` (legado) | Intentos, éxitos y fallos separados |
| ¿Corrigen BOX? | `box_ajuste_abierto`, `dnp_ajuste_aplicado` | Abrieron editor y aplicaron corrección |
| ¿Generan PDF/OMA? | `dnp_paquete_creado`, `dnp_paquete_error` | Archivos realmente construidos; NO envío |
| ¿Comparten PDF/OMA? | `dnp_compartir_selector` | Selector abierto; NO comprobación de transferencia |
| ¿Hacen pedido laboratorio? | `laboratorio_abierto`, `laboratorio_paquete_creado`, `laboratorio_compartir_selector` | Pedido visitado, exportado, selector abierto |
| ¿Ven precios? | `inicio_planes_tocado`, `planes_vistos`, `planes_consulta_iniciada` | Intención e interacción comercial |
| ¿Google Play devuelve ofertas? | `planes_consulta_resultado` con estado ok/parcial/sin_ofertas; `planes_consulta_error` | Disponibilidad de hasta 4 opciones; `planes_play_consultados` (legado) lleva conteo |
| ¿Qué plan les interesa? | `plan_seleccionado` (legado) | Producto y mensual/anual; NO checkout |
| ¿Cuánto examinan planes? | `planes_cerrados`, parámetro `duracion_ms` | Tiempo aproximado entre entrada y destrucción de pantalla, NO lectura continua |
| ¿Por qué no pudieron pagar? | `pago_no_disponible` con `sin_backend` | Intento bloqueado a propósito; NO cargo |
| ¿Tienen compra visible localmente? | `billing_estado_local` con estados `comprado_sin_verificar` o `pendiente_sin_verificar` | Solo estado de BillingClient en ese dispositivo, NO dinero ingresado, NO acceso |
| ¿Pagaron efectivamente? | **Google Play Console / servidor de verificación** | Hoy no hay compra funcional desde la app: NO usar eventos locales como prueba |

## Dimensiones y métricas para dar de alta en GA4
Analytics > Definiciones personalizadas:
- Dimensiones de evento: `modulo`, `estado`, `detalle` (todas de baja cardinalidad).
- Dimensión de evento ya existente útil: `plan` (valor conocido `<producto>_<basePlan>`); `pantalla` (si se desea desglose de pantallas).
- Dimensión de usuario: `canal_app` (valores `debug_local` o `play`).
- Métrica de evento opcional: `duracion_ms`, unidad milisegundos. No sumar duraciones de pantalla de un mismo usuario indiscriminadamente.
- GA4 captura automáticamente `app_version`, plataforma, país, dispositivos, origen y sesiones donde corresponda; verificar en la propiedad.

## Exploraciones recomendadas (medir usuarios únicos por paso, no suma de eventos)
1. FUNNEL MEDICION PRECAL: `inicio_abierto` > `inicio_precal_tocado` > `precal_captura_iniciada` > `precal_medicion_ok` > `precal_resultado_visible`.
2. FUNNEL COMPARTIR: `precal_resultado_visible` > `precal_compartir_selector`; y `dnp_resultado_visible` > `dnp_paquete_creado` > `dnp_compartir_selector`.
3. FUNNEL DNP: `precal_resultado_visible` > `dnp_pantalla_captura` > `dnp_captura_iniciada` > `dnp_medicion_ok`.
4. FUNNEL COMERCIAL: `inicio_abierto` > `planes_vistos` > `plan_seleccionado` > `pago_no_disponible`. La conversión a COMPRA PAGADA queda SIN IMPLEMENTAR hasta servidor.
5. DIAGNOSTICO: porcentaje de `precal_medicion_fallida`, `dnp_medicion_fallida`, `planes_consulta_resultado` estado sin_ofertas, agrupando por `canal_app`/app_version.
6. RETENCIÓN: cohortes de `first_open`, `session_start`, usuarios activos 7/28 días, recencia de `precal_medicion_ok`.
7. SEGMENTOS: visitó planes/no tocó plan; mide/no exporta; inicia DNP/no termina; solo Precal; pidió laboratorio; 2+ sesiones; abandonó captura (comparar usuarios únicos).
8. RECURSOS: `duracion_ms` de `precal_medicion_ok` y `dnp_medicion_ok`, solo duración observada de esas fases, no tiempo de sesión.

## Validación en Firebase Console (no suponer entrega remota solo por Logcat)
1. Android debug: `adb shell setprop debug.firebase.analytics.app com.dg.precaldnp.uitest`.
2. Firebase Console > Analytics > DebugView: comprobar eventos manualmente al iniciar app, capturar, fallar, completar Precal, guardar FIL, abrir selector, entrar DNP, generar PDF/OMA y tocar cada plan.
3. Al terminar: `adb shell setprop debug.firebase.analytics.app .none.`.
4. Abrir Play-installed release `com.dg.precaldnp`: verificar propiedad correcta, `canal_app=play` y consultas reales de productos/base plans. La variante debug `.uitest` no asegura las mismas ofertas que Play.
5. Las cifras estándar pueden requerir horas; las dimensiones recién registradas tardan hasta 24-48 h.
6. Separar testers/desarrolladores en informes: debug genera tráfico falso para métricas de negocio. Registrar solo datos que correspondan a la política de privacidad y Data Safety.

## Límites para identificar personas
- Sin sesión autenticada no es legítimo afirmar que sabemos el nombre, comercio o email de quien abrió o midió.
- GA4 agrupa por identificadores seudónimos de instalación/sesión, sujetos a consentimiento y retención.
- Si luego existe login real, usar como `user_id` únicamente ID interno no identificable, bajo política de privacidad y permisos. Nunca nombres, emails ni documento.
- Exportar a BigQuery para series temporales por `user_pseudo_id` requiere enlace/configuración del propietario de Firebase/GA4; no habilitado aquí.
- El share sheet solo confirma apertura del selector, no destino, no recepción ni lectura.

## Billing — estado y bloqueo funcional
- `PlansActivity3250`: consulta en Google Play dos productos `precaldnp_precal` y `precaldnp_completo` con base plans `monthly` / `annual`.
- El usuario puede tocar cuatro opciones; el botón muestra aviso sin lanzar BillingFlow.
- `PlayBilling3250.launchSubscription3250` devuelve `DEVELOPER_ERROR: billing_backend_verification_required` deliberadamente.
- La nueva consulta local `queryPurchasesAsync(SUBS)` es **pasiva**. No transmite purchaseToken a Firebase, no ACK ni grants.
- Para habilitar compra real: definir identidad de usuario autenticada, vincular cuenta a compra, Play Console API con cuenta de servicio en backend, `purchases.subscriptionsv2.get`, validación de estado/entitlement/unicidad, ACK en servidor, restauración, cancelación, reembolso, RTDN, cuotas atómicas en BD y comprobación de privacidad.
- Backend `dgoria2-svg/dnpxia` revisado: `apps/api/src/routes/billing.ts` usa Stripe Checkout para suscripciones POR LABORATORIO, NO verifica compras in-app de Google Play.
- Fuente de dinero real mientras tanto: Play Console > Monetizar > Suscripciones y reportes financieros (según la vista de la consola), no `billing_estado_local` ni `pago_no_disponible`.

## Publicación
Esta rama está en fase de instrumentación. Antes de generar un nuevo AAB:
- Ejecutar `:app:testDebugUnitTest`, `:app:assembleDebug` y verificar DebugView.
- Revisar Data Safety/consentimiento, ofertas Play reales y otros permisos.
- La numeración candidata ya es **versionCode 3 / versionName 1.0.2**, sin tocar el respaldo `testerv2` code 2. Antes de subir, comprobar que el código 3 aún no exista en Play Console.
- No usar GitHub Actions por falta de créditos. No atribuir conversiones monetarias antes de existir verificación de servidor.

## Fuentes oficiales
- https://firebase.google.com/docs/analytics/android/events
- https://firebase.google.com/docs/analytics/android/user-properties
- https://firebase.google.com/docs/analytics/debugview
- https://developer.android.com/google/play/billing/integrate
