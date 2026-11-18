# XIADNP — Primer candidato real de producción, prueba interna Play
Fecha: 18-11-2026

## Contrato de identidad
- Paquete de producción: com.dg.precaldnp; nunca el paquete .uitest.
- Variante: release con R8 y reducción de recursos. No debug ni r8Qa.
- Un único AAB firmado con la clave de subida registrada. Probar el mismo AAB en la pista interna y, si es aceptado sin cambios, promover ese artefacto a producción.
- Verificar en Play Console el máximo versionCode usado anteriormente, también en pruebas. El valor actual del código fuente es 3; NO suponer que se puede reutilizar.
- Mantener idénticos pipeline Precal → Face → BOX → Results, exportación FIL/PDF/OMA, Analytics y configuración Firebase.
- Ningún PNG/CSV/JSON diagnóstico ni comparación descartada en ejecución normal; conservar solamente imágenes temporales necesarias para calcular y exportar.
- Nunca subir keystore, contraseña, material de firma o datos de pacientes a GitHub.

## 1. Congelar y auditar
En PowerShell, desde la carpeta AndroidStudioProjects\DNPxIA, después de guardar los cambios locales:
~~~powershell
git fetch origin
git switch --track origin/fix/no-diagnostics-nasal-inset-20261118
git log -1 --oneline
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\production_candidate_play_gate_20261118.ps1
~~~
Si la rama ya existe localmente, usar git switch fix/no-diagnostics-nasal-inset-20261118 en lugar de --track. No tocar app/release/.

El gate comprueba package, minificación R8, Firebase RELEASE separado de DEBUG, Analytics, productos Billing y ausencia de archivos de diagnóstico WorkMatch. Ejecuta todas las pruebas unitarias, lint de release y arma el AAB; registra errores sin inventar un PASS. No firma, no publica y no cambia versionCode. Su informe es app\build\reports\production-candidate\XIADNP_PLAY_INTERNAL_GATE.txt.

## 2. Firma real
- Confirmar versionCode disponible en Play Console. El nuevo debe ser superior a los anteriores del mismo paquete.
- En Android Studio seleccionar Build > Generate Signed Bundle / APK > Android App Bundle > app > release.
- Usar la CLAVE DE SUBIDA EXISTENTE que coincide con Play App Signing. No crear una clave distinta.
- Repetir el chequeo de firma sin recompilar:
~~~powershell
powershell -NoProfile -ExecutionPolicy Bypass -File .\scripts\production_candidate_play_gate_20261118.ps1 -InspectOnly
~~~
- Comparar en Play Console el certificado/código del paquete; jarsigner no puede confirmar la identidad de la clave ante Google.

## 3. Pista interna
- Play Console > Test and release > Testing > Internal testing; subir el AAB firmado.
- Configurar emails testers. Abrir enlace opt-in con la cuenta tester y aceptar participación.
- INSTALAR DESDE PLAY (no adb): valida distribución real, paquete y elegibilidad de suscripciones.
- Probar actualización encima de la instalación actual sin borrar datos; repetir instalación limpia en otro dispositivo/perfil.
- No ascender a producción hasta obtener evidencia del recorrido completo.

## 4. Recorrido de validación en el dispositivo
- Arranque y permisos; detección de fallos antes de primera captura.
- Precal con hoja A4 y aro físico conocido; medir dimensiones FIL.
- Face con anteojos; proyectar FIL, medir DNP/altura, corregir BOX.
- Resultados y recortes de ojo; compartir PDF/OMA; comparar medidas físicas y radios.
- Revisar formato OMA TRCFMT/R/A, EYESIZ, BRGSIZ entero y DBL decimal conforme Vision Council. En Precal autónomo no exigir BRGSIZ/DBL: no conoce aún puente definitivo.
- No imágenes ni JSON/CSV de auditoría; se permiten únicamente archivos temporales de pipeline/recorte/resultados.
- Pantalla Planes consulta Play: precaldnp_precal y precaldnp_completo, mensual/annual; mostrar moneda/precio desde Play, nunca inventar. Si una oferta no está habilitada, indicar no disponible.

## 5. Firebase y Play Console
Firebase DebugView sobre paquete REAL:
~~~powershell
adb shell setprop debug.firebase.analytics.app com.dg.precaldnp
~~~
En Firebase Console > Analytics > DebugView verificar eventos reales de inicio, apertura de planes, respuesta de Billing, Precal completado, DNP completado, ajuste BOX, PDF+OMA y compartir. Comprobar propiedad de usuario canal_app=play. Logs locales NO garantizan envío remoto.
Al finalizar:
~~~powershell
adb shell setprop debug.firebase.analytics.app .none.
~~~
Comprobar Play Console: informe previo al lanzamiento, Android Vitals (crashes, ANR, compatibilidad), cuando los datos existan. Registrar ausencia de datos y revisar ficha, Data Safety, permisos y política de privacidad. No enviar por Analytics pacientes, fotos, JOB, FIL, recetas, valores privados ni purchaseToken.

## 6. Bloqueadores de MONETIZACION
El código tiene consulta real de productos y precios, pero el checkout sigue desactivado. Tampoco dispone de backend autenticado de verificación de purchaseToken, ACK, restauración, RTDN, renovaciones, revocaciones y cuota atómica por usuario. La cuota actual de usos gratis es local y no sirve como control comercial seguro.

Por ello la prueba interna SÍ puede validar medición completa, R8, Firebase, consulta Billing y distribución real; pero NO puede demostrar cobros ni habilitar producción comercial con suscripciones hasta cerrar esas integraciones.

## 7. Umbral de promoción
Promover el MISMO AAB únicamente cuando:
1. Release signed + versionCode y certificado aceptados por Play.
2. Pruebas Gradle + lint + R8 aprobados; resolver fallas de regresión.
3. Recorrido físico Precal/Face/BOX/PDF/OMA exitoso en dispositivo real.
4. Firebase DebugView del paquete real verificado, sin exponer información sensible.
5. Ofertas reales disponibles para las cuentas y países objetivo.
6. Crash/ANR y políticas revisadas, con evidencia documentada.
7. Checkout y autoridad de acceso implementados, o lanzamiento expresamente SIN compras habilitadas.

Hasta entonces: CANDIDATO PARA PRUEBA INTERNA, NO PRODUCCION APROBADA.
