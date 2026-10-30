# Work mask OpenCV — prueba visual en FACE

En cada captura FACE con ambas pupilas reales se ejecuta el algoritmo de
`GlassesFrontMasker3250` del repositorio dnpapp, commit
`4552b57f8eb71a6694c77142a7203f2307b6f4f4`, hasta `workMaskU8`.
GrabCut usa las mismas semillas pupilares, cinco iteraciones y el mismo
procesamiento posterior. El recorte propio se calcula sobre la foto actual sin
redimensionar. Los buffers se mantienen locales al recorte para evitar construir
las cinco máscaras de tamaño completo del módulo antiguo.

En la galería, carpeta `Pictures/medirDNP`, buscar un mismo prefijo
`WORKMASK_<timestamp>`:

- `_GRABCUT_RAW.png`: primer plano de GrabCut antes de limpieza y relleno.
- `_BINARY.png`: workMask final después de limpieza, relleno y dilatación de 4 px.
- `_GREEN.png`: workMask final superpuesta en verde sobre el recorte RGB actual.

El `_AUDIT.json` se guarda en `Download/medirDNP`. Incluye recorte, pupilas, estado
flash informado por la captura, cantidad de píxeles y tiempo total de este ensayo.
El log usa `WORKMASK_CAPTURE3250`. Sin dos pupilas reales se registra SKIPPED.

Probar una captura con flash y otra sin flash manteniendo montura y distancia.
Este ensayo no cambia la configuración de flash, el ajuste FIL, la escala ni
las métricas. EfficientSAM conserva su ejecución. La región workMask incluye los
interiores de las lentes y puede incluir piel: no equivale al material del aro.
No requiere pesos adicionales. Compilación y prueba del APK pendientes en el
teléfono, por indicación del usuario.
