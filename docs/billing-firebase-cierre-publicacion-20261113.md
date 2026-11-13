# Cierre técnico de Firebase, Billing y publicación — 13-11-2026

## Estado del código (RAMA UNIFICADA, no publicada)
- Componente óptico: `DnpFacePipeline3250.kt` del pipeline corto.
- Firebase Analytics: `App.onCreate()` inicializa Firebase explícitamente. Los recursos `google_app_id` del APK debug (`com.dg.precaldnp.uitest`) y release (`com.dg.precaldnp`) son distintos.
- Eventos: `PrecalAnalytics3250`. La existencia del XML o `initConfigured=true` no equivale a recepción verificada en DebugView.
- Planes: `precaldnp_precal` (mensual/anual) y `precaldnp_completo` (mensual/anual). `PlansActivity3250` muestra información y precios de Play cuando existen.
- Facturación: checkout inhabilitado en UI y en el helper `PlayBilling3250`; no se reconoce compra ni se otorga entitlement localmente. No hay llamada ACK cliente.
- Prueba de uso: 5 Precal + 5 DNP en SharedPreferences para staging; no habilitar bloqueo de servicio basado en esos valores locales.
- FIL/PDF: previsualización 1:1 desde FIL plano. Un FIL o puente ausente abortan PDF en vez de producir páginas vacías. Pedido de laboratorio PDF/OMA usa snapshot consistente.
- Spline **rama candidata fix/precal-fil-local-evolution-20261113**: aplicado en primera captura FIL tanto en debug como en release; únicamente reconstruye excursiones locales que superan controles de tangente, forma, área y BOX. Registra `CONTOUR_EVOLUTION3250`; release publicada y ramas congeladas NO se modifican. Falta validación física y AAB final antes de distribuir.

## Comprobaciones externas faltantes que NO puede suplir la compilación
1. Firebase Console > proyecto `precaldnp`: comprobar que se reciben en DebugView los eventos de **ambas** aplicaciones Android, separadamente. Prueba concreta: inicio, primera captura, resultado Precal, facial, resultado DNP, intento de compartir, planes abiertos.
2. Documentar Data Safety, consentimiento y política de privacidad; no emitir foto, receta, DNP, FILE, paciente, número de trabajo ni token.
3. Play Console > `com.dg.precaldnp`: crear/verificar los dos ID de suscripción y sus planes base `monthly` y `annual`; recuperar cuatro precios locales mediante BillingClient, con cuentas de tester.
4. Contar con identidad autenticada y un backend persistente para **cuota atómica 5+5**.
5. Conectar compra **sólo cuando exista** un backend que acepte un token ligado al usuario y consulte `purchases.subscriptionsv2.get` (Google Play Developer API); validar paquete, producto, periodo, estado, vencimiento, titularidad y unicidad global del token antes de otorgar acceso.
6. ACK en backend al otorgar acceso y consumo idempotente de notificaciones RTDN; soportar renovaciones, upgrades/downgrades, cancelaciones, reembolsos, restauración y revocaciones.
7. No guardar credenciales de Google Play Developer en APK, código Git ni XML Firebase. No marcar como cobro real una oferta de Play sin confirmación del servidor.
8. Validar todas las pruebas generales, en particular las regresiones heredadas: JugoprexCircleCalibration, RawBridgeShare, PrecalNasalThickness, PrecalNormalizedRegistration, ManualBoxCommonPose y PrecalRigidRadialAudit.
9. Muestras reales repetibles del armazón: comparar RGB/EdgeMap/Sobel, FIL plano de la rama candidata con el test publicado, BOX y PDF/OMA antes de distribuir el spline activado en release. No alterar ni retirar el test ya publicado.
10. Preparar AAB firmado, versionCode de lanzamiento, screenshots, política, formulario Data Safety y Play Vitals. Nunca subir un build de CI no validado como producción.

## Contrato de backend para poder habilitar Billing (NO implementado todavía)
- `POST /billing/google/verify`: sesión válida, `purchaseToken`, `productId`; respuesta de estado *server-verified*, jamás por estado local de BillingClient.
- `GET /me/access`: plan, fin de vigencia y cuotas Precal/DNP firmadas por el servidor.
- `POST /usage/consume`: consumo idempotente por trabajo/medición, decremento transaccional.
- `POST /billing/google/rtdn`: endpoint autenticado para notificación del servidor/Google PubSub, revalidación y actualización de vigencia.
- La contraseña de servicio / Google service-account y los tokens OAuth quedan sólo en el servidor. Las métricas Firebase NO sustituyen la autoridad de accesos.

## Publicación bloqueada hasta que
- Pipeline limpio intacto.
- CI verde y APK debug verificado sobre teléfono.
- PDF 1:1 comprobado contra dimensiones físicas (no sólo dibujo).
- Firebase DebugView confirmado.
- Backend comercial seguro con restauración y manejo de errores, o lanzamiento declarado **sin pagos**, sin mensajes que prometan checkout funcional.
