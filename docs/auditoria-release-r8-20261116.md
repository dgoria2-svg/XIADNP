# Precal DNP — auditoría de publicación R8, versión candidata 1.0.2 (code 3)
Fecha: 2026-11-16. No publicar sin recorrido físico y verificaciones siguientes.

## Ramas y seguridad
- `testerv2` = respaldo óptico code 2 / 1.0.1. NO TOCAR.
- `feature/testerv2-firebase-billing-funnel-20261113` = candidata Firebase/Billing code 3 / 1.0.2. R8 desactivado; NO TOCAR mientras se ensaya.
- `experiment/release-r8-v102-20261116` = única rama con minificación R8, recursos reducidos, símbolos nativos y compilación QA firmada con debug.
- El APK `r8Qa` usa `com.dg.precaldnp.uitest` y FIRBASE DEBUG de esa aplicación (solo telemetría; **no** se puede validar precios de Play con él).
- No ejecutar GitHub Actions, no hacer `git add -A`, no subir claves ni AAB de prueba al repositorio.

## Resultado de auditoría del código inicial
- AGP 9.0.1, Gradle 9.1, target 36, min 29, OpenCV 4.13.0, MediaPipe Tasks 0.10.26, ML Kit face detection 16.1.7, Billing 9.1.0 y Firebase BoM 35.1.0.
- `release.isMinifyEnabled=false`, sin reducción de recursos; `app/proguard-rules.pro` era prácticamente vacío.
- `app/src/main/assets/face_landmarker.task` (~3.76 MB) y `RadiusBias.dat` deben sobrevivir al empaquetado.
- Recursos XML `haarcascade_* ` y PDF A4 deben sobrevivir al empaquetado; no reemplazar modelos ni imágenes.
- Firma release no está definida en Gradle; no introducir certificados en Git. Seguir usando la clave original con Android Studio al generar el AAB firmado.
- `gradle.properties` incluye `android.r8.strictFullModeForKeepRules=false`; no cambiar esa propiedad simultáneamente con la adopción inicial de R8.
- `PrecalAnalytics3250` usaba `activity.javaClass.simpleName`; con R8 esos nombres cambian. En esta rama se sustituyeron por etiquetas de pantalla fijas.
- Precal + DNP + OMA + PDF + Firebase + Billing: sin modificar cálculos ni lógica comercial.

## Incidente real R8 — 2026-11-16, DNP no abría
- Build experimental `r8Qa`: `:app:assembleR8Qa :app:assembleRelease :app:bundleRelease` terminó **BUILD SUCCESSFUL**, con mapping `r8Qa` y release. **Compilar no validó funcionamiento.**
- Prueba física: cámara Precal operó, salida `SED/FIL ok=1 n=800 H=52.47 V=42.48`, ResultsPrecal abrió, intento DNP registrado a las 17:00:37.921.
- A las **17:00:38.004**: `FATAL EXCEPTION: main` -> `java.lang.NullPointerException` `Class.isInterface()` (sobre clase nula) desde `java.lang.Class.isAssignableFrom` -> `android.os.Parcel.readParcelableCreatorInternal` -> `DnpFaceCaptureActivity.onCreate(DnpFaceCaptureActivity.kt:299)`.
- El codigo lee `Intent.getParcelableExtra(EXTRA_SHAPE_TRACE, ShapeTraceResult::class.java)`. El `ShapeTraceResult` implementa `Parcelable` con `companion object CREATOR : Parcelable.Creator<ShapeTraceResult>`.
- Diagnóstico específico: el camino de CREATOR en caché de Android 13 realiza `creator.getClass().getEnclosingClass()` y requiere que el resultado no sea null. El comportamiento es consistente con R8 eliminando o modificando metadata de la clase anidada CREATOR. El registro por sí mismo prueba la falla de deserialización; la hipótesis exacta de metadata requiere recompilar y re-probar.
- Cambio aislado: reglas `-keepattributes InnerClasses,EnclosingMethod` y `-keep class` para `ShapeTraceResult` / `ShapeTraceResult$CREATOR`. No se tocó lógica FIL/DNP.
- **Estado: CORRECCIÓN PENDIENTE DE PRUEBA EN TELÉFONO. NO subir este AAB ni mezclar rama experimental.**
- Referencia Android AOSP: https://android.googlesource.com/platform/frameworks/base/+/refs/tags/android-13.0.0_r78/core/java/android/os/Parcel.java

## Segundo incidente R8 — 2026-11-16 17:21:10: DNP abre pero NO mide
- Log físico `Texto pegado(20261116-202309).txt`: Precal `SED/FIL ok=1 n=800 H=52.36 V=42.31`. DNP abre, acepta FIL original y cámara CameraX lista. La primera falla de `Parcelable` YA NO se reproduce.
- **Causa comprobada**: `DISTANCE_PROBE3250 preview_landmarker_init_failed=RuntimeException:Field platform_ for t6.b0 not found` a las 17:21:10.293. MediaPipe Tasks FaceLandmarker no puede construir su grafo y la medición queda inoperante.
- `DnpFaceCaptureActivity.kt` tenía `catch (_: Throwable) { null }` para el landmarker principal (modo IMAGE); el error quedaba oculto. Se conserva flujo pero ahora se emite stack trace `DNP_IRIS_ENGINE_INIT_FAILED3250` y Toast usando string existente; las inicializaciones exitosas IMAGE y VIDEO también quedan registradas.
- R8 ofusca miembros internos de clases generadas por `protobuf-javalite`, que se leen por reflexión; es exactamente la firma documentada por los autores.
- Reglas **oficiales** agregadas: `-keep class com.google.mediapipe.proto.** { *; }`, `-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }`, `-keep class com.google.common.flogger.** { *; }`.
- Fuente MediaPipe issue #5514 https://github.com/google-ai-edge/mediapipe/issues/5514#issuecomment-2206685775
- Fuente Protobuf Lite https://android.googlesource.com/platform/external/protobuf/+/master/java/lite.md
- **Estado: pendiente compilar e instalar r8Qa y verificar `DNP_IRIS_ENGINE_INIT3250 status=OK mode=IMAGE`, `mode=VIDEO`, estimación de distancia y medición real. No publicar.**

## Tercer incidente R8 — 2026-11-16 19:32:23: crash nativo JNI en VIDEO
- Fuentes: `Texto pegado(20261116-223301).txt` y `DNP-R8-fallo.txt` de la prueba física. Precal genera FIL y `DnpFaceCaptureActivity` abre con éxito.
- **Ambos motores MediaPipe arrancan**: `DNP_IRIS_ENGINE_INIT3250 status=OK mode=IMAGE` a las 19:32:22.533; `status=OK mode=VIDEO` a las 19:32:22.601. El `Field platform_` anterior dejó de reproducirse.
- 19:32:23.274 `NoSuchFieldError: no "Ljava/lang/String;" field "typeName" in class "Lcom/google/mediapipe/framework/ProtoUtil$SerializedMessage;"` desde `PacketCreator.nativeCreateProto` / análisis VIDEO, seguido de `SIGABRT`. Causa: contrato JNI espera campo Java por nombre y R8 lo elimina/ofusca.
- **Fix quirúrgico**: añadir literalmente las cinco reglas oficiales del archivo `mediapipe/java/com/google/mediapipe/framework/proguard.pgcfg`, especialmente `-keep class com.google.mediapipe.framework.ProtoUtil$SerializedMessage { *; }`. Fuente: https://github.com/google-ai-edge/mediapipe/blob/master/mediapipe/java/com/google/mediapipe/framework/proguard.pgcfg
- No se cambió código óptico, MediaPipe API, captura, métricas, FIL, ni Firebase. El AAB de Google Play y la prueba cerrada no fueron modificados por esta rama experimental.
- **Estado: pendiente de compilar `assembleR8Qa` e instalar en teléfono.** Esperar `status=OK` de ambos landmarker, ausencia de `SIGABRT`, distancia y resultado de medición real; después inspeccionar métricas de DEX con `android analyze` del AAB. No subir a Play antes de validar.

## Cuarto incidente R8 — 2026-11-17 10:36:17: BOX falla por Parcelable; causa confirmada
- Evidencia: `DNP-R8-BOX.txt` registrado tras pulsar el botón desde Resultados DNP.
- 10:36:17.520 `PRECAL_ANALYTICS3250 evento=box_ajuste_abierto`; 10:36:17.522 `START ... ManualBoxActivity3250`.
- 10:36:17.592 **FATAL EXCEPTION main**: `NullPointerException Class.isInterface() on a null object` -> `Class.isAssignableFrom` -> `Parcel.readParcelableCreatorInternal` -> `Intent.getParcelableExtra` -> `ManualBoxActivity3250.onCreate`.
- La transferencia es `ResultsActivity -> ManualBoxActivity3250` con `EXTRA_ORIGINAL_RESULT_3250: MeasurementResult` (Kotlin `@Parcelize`). El `Creator` anidado perdió contrato de clase contenedora con R8. NO es fallo de GZIP, cálculo BOX, FIL, OpenCV ni MediaPipe.
- Tras el crash Android mata proceso y vuelve a la Activity previa `ResultsPrecalActivity`; no existe navegación explícita de BOX a Precal.
- **Fix en rama experiment**: `-keep class com.dg.precaldnp.model.MeasurementResult { *; }`, `-keep class com.dg.precaldnp.model.MeasurementResult$* { *; }`; igualmente `PrecalMetrics` y `PrecalMetrics$*` por ser `@Parcelize`. Se preservan `InnerClasses,EnclosingMethod` y el `ShapeTraceResult$CREATOR` ya protegido.
- Estado: fix y tests incorporados, **PENDIENTE compilar/ejecutar en teléfono** y verificar que editor abre y aplica mediciones, que PDF/OMA incluyen el resultado corregido y no se producen nuevos crash.

## Auditoría de TODOS los usos de Parcelable y circuito de salida — 2026-11-17
- Revisadas **190 fuentes Kotlin** en `app/src/main/java` de esta rama (incluidos UI, modelos, facepipeline, vision, share y red). Solo **tres tipos propios** implementan `Parcelable`: `ShapeTraceResult`, `PrecalMetrics`, `MeasurementResult`. Se auditaron sus clases `CREATOR` explícitas o generadas por Kotlin Parcelize.
- `StillCaptureActivity -> ResultsPrecalActivity`: `ShapeTraceResult` y `PrecalMetrics` via `Intent.putExtra` / `getParcelableExtra`. `PhotoProjectionGeometry3250` y `PrecalFrontalPrior3250` via `Serializable` (contratos DIFERENTES, no Parcelable).
- `ResultsPrecalActivity -> DnpFaceCaptureActivity`: `ShapeTraceResult` via `Parcelable`; `android.net.Uri` para FIL/imagen (tipo de plataforma, R8 no lo ofusca).
- `DnpFaceCaptureActivity -> ResultsActivity`: `MeasurementResult` via `Parcelable`; `ResultsActivity.onSaveInstanceState` también lo guarda para pantalla y base automática.
- `ResultsActivity -> ManualBoxActivity3250 -> ResultsActivity`: `MeasurementResult` (original y devuelto) via `Parcelable` con `StartActivityForResult`. Archivo GZIP/JSON de sesión BOX por `String` path. Resultado confirmado actualiza `result`, imagen, métricas; la fuente FIL se conserva original.
- `ResultsActivity -> WorkDataActivity3250`: `MeasurementResult` **actual vigente** via `Parcelable`, incluso después de aplicar BOX. `WorkDataActivity3250` rellena su formulario desde ese resultado.
- `ResultsActivity -> DnpPdfExporter3250/DnpOmaExporter3250`: **llamadas normales a funciones**, ambas reciben el mismo `result` actual, no Parcelable. OMA conserva `TRCFMT/R/A` del FIL fuente; usa DNP, alturas y puente físico verificado. PDF recibe `MeasurementResult` e imagen y FIL plano.
- `WorkDataActivity3250 -> LaboratoryOrderExporter3250`: llamada normal; `finalResult3250` construye un único resultado corregido por los campos manuales del pedido y alimenta OMA y PDF. Puente nominal/físico se valida explícitamente; no se inventan valores de ojo ausente.
- Para compartir PDF/OMA con otras apps: `Intent.ACTION_SEND_MULTIPLE`, `Intent.EXTRA_STREAM` lleva dos objetos **`android.net.Uri`** (`Parcelable` del sistema) proporcionados por `FileProvider`. El contenido PDF/OMA no usa Parcelable.
- Además hay clases `Serializable` independientes (`PrecalFrontalPrior3250`, `PhotoProjectionGeometry3250`, y estado de escala en `FullPhotoScale3250`); son una ruta Java distinta que no justifica una regla CREATOR. Evitar ampliaciones generales de keep sin fallo reproducido.
- **Test nuevo** `ParcelableCircuit3250Test.kt` (Robolectric API 33): marshalling `Parcel` real de los 3 tipos, recorridos Intent de Resultados/BOX/Laboratorio, `Bundle` de estado, ambos `Uri` de compartir PDF/OMA; verifica DNP/alturas corregidas y registros OMA `IPD/OCHT/DBL/BRGSIZ/R`.
- Los tests JVM/Robolectric **NO ejecutan el APK R8 optimizado**. Las pruebas en dispositivo son la autoridad final; compilar no equivale a validar.
- Android confirma que el `CREATOR` debe mantener su relación de clase anidada con el `Parcelable` (`Class.getEnclosingClass()`); no basta conservar solo el campo `CREATOR`. Fuentes: https://developer.android.com/reference/android/os/Parcel y https://developer.android.com/topic/performance/app-optimization/keep-rule-examples
- **Diagnóstico de exportación sin errores ocultos**: `DnpOmaExporter3250.create3250` registra `DNP_OMA_EXPORT3250 create_failed` con stack trace; `WorkDataActivity3250` registra `LAB_EXPORT3250 export_failed` si falla el paquete. No cambian validaciones ni salidas.


## Prueba final de aceptación obligatoria (teléfono R8-QA)
1. `Precal -> Resultado FIL`: contorno 800 puntos, dimensiones/foto y fuente originales correctos.
2. `Medición DNP -> Resultados`: MediaPipe IMAGE/VIDEO inicia sin error, medición real y valores visibles.
3. `Ajuste del BOX`: pantalla abre SIN crash; mueve una barra y confirma; aplicar vuelve a Resultados DNP con valores corregidos.
4. `Compartir` desde Resultados DNP: se crean y se abren **ambos** archivos PDF/OMA del mismo JOB numérico; PDF y OMA reflejan valores corregidos; FIL R/A permanece intacto.
5. `Laboratorio`: abrir desde Resultados ya corregidos; verificar precarga; completar los campos exigidos del pedido y compartir ambos archivos; revisar JOB/puente/DNP/alturas/receta y monocular si corresponde.
6. Repetir segundo ciclo y comprobar que `FATAL EXCEPTION`, `SIGABRT` y `NoSuchFieldError` estén ausentes; conservar log, mapping R8 y archivos PDF/OMA de referencia. **No publicar si falla un paso.**

## Primera compilación, solo en PC Windows
1. Mantener copias del estado anterior antes de cambiar rama; **no ejecutar `git restore` sobre cambios no examinados**.
2. `git status`; `git fetch origin`; `git switch experiment/release-r8-v102-20261116`; `git pull --ff-only origin experiment/release-r8-v102-20261116`.
3. `.\gradlew.bat :app:assembleR8Qa :app:assembleRelease :app:bundleRelease --stacktrace`
4. Si falla R8, revisar el error / `missing_rules.txt`. No agregar `-dontwarn` global ni `-keep class ** { *; }` por intuición.
5. Si compila, comprobar que existan `app/build/outputs/mapping/release/mapping.txt` y el `app/build/outputs/bundle/release/app-release.aab` (este AAB puede estar **sin firmar**, NO subir).
6. Comprobar si el empaquetado indica que no pudo extraer símbolos de dependencias nativas ya depuradas. No afirmar que los símbolos están completos sin confirmación.

## Instalación QA — aplicación distinta de Google Play
```powershell
& "$env:LOCALAPPDATA\Android\Sdk\platform-tools\adb.exe" install -r "app\build\outputs\apk\r8Qa\app-r8Qa.apk"
```
- El APK QA se firma con la **clave debug** y usa `com.dg.precaldnp.uitest`, no sustituye la instalación de `com.dg.precaldnp` desde Google Play.
- Al compartir identificador y clave debug con la variante debug local, puede actualizar su instalación y conservar sus datos.
- Verificar startup, autorización de cámara, captura FIL flash apagado, frontal con flash, geometría, corrección de excursiones, resultado FIL, guardado FIL, compartir, rostro DNP, medición, BOX, PDF/OMA y Firebase.
- Repetir las pruebas físicas contra el respaldo code 2. Si cambia el valor FIL o falla abrir un recurso, abortar adopción R8.
- Las cuatro pruebas unitarias heredadas no se consideran aprobadas por compilar R8; requieren auditoría independiente.

## Comprobaciones necesarias antes de Play
- Android 16 target 36: navegación edge-to-edge, insets, cámaras, pantalla completa y orientación en tamaños de pantalla diversos.
- AAB con bibliotecas `.so` de OpenCV y MediaPipe: verificar compatibilidad 16 KB **incluyendo alineación ELF**, no solo empaquetado ZIP. Usar Android Studio APK Analyzer / avisos de Play y `bundletool` si está disponible. AGP 9.0.1 soluciona parte del empaquetado, pero no arregla una biblioteca nativa precompilada incompatible.
- Guardar mapeo R8 `mapping.txt` **por versión exacta** y comprobar que Play Console lo adjunte al subir el AAB firmado; los AAB modernos suelen incorporar el archivo automáticamente.
- Guardar símbolos nativos de ese AAB si existen. Nunca versionar claves, rutas de keystore o contraseñas.
- Revisar Data Safety y política de privacidad por los eventos de Firebase (incluso analytics seudónimo).
- Revisar prueba de 4 precios y compra con cuenta tester de licencia desde **`com.dg.precaldnp` distribuida en Play**, no desde `.uitest`.
- La compra sigue deshabilitada hasta que exista backend verificando Google Play purchaseToken + titularidad + RTDN/ACK; ningún evento `billing_estado_local` equivale a ingreso.

## Documentación oficial
- https://developer.android.com/topic/performance/app-optimization/adopt-optimizations-incrementally
- https://developer.android.com/topic/performance/app-optimization/keep-rules-overview
- https://developer.android.com/build/include-native-symbols
- https://developer.android.com/guide/practices/page-sizes
- https://support.google.com/googleplay/android-developer/answer/9848633
