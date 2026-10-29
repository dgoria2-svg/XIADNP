# EVF-SAM2 completo en el pipeline FACE

FACE ejecuta EVF-SAM2 sobre `stillBmp`, la foto actual completa, con el prompt fijo
`eyeglass`. Ya no usa los tensores ni la foto de referencia para las capturas.
El modelo conserva SAM2-Large y BEIT-3-Large; no se cambia por MobileSAM ni INT8.

## Instalación y uso

1. Actualizar la rama `experiment/evf-sam2-native-20261029`, compilar e instalar.
2. Importar una sola vez las cuatro partes ya entregadas desde el icono
   `EVF-SAM2 prueba` > `Importar carpeta EVF`. Los modelos quedan instalados.
3. Volver a la aplicación habitual y realizar Precal y captura FACE normalmente.
   No hace falta ejecutar la prueba de foto fija.

Si ya se importaron los modelos, no hace falta descargarlos otra vez.
También se pueden empaquetar `manifest.json` y los tres modelos ONNX en
`app/src/main/assets/evf_sam2/`. Ese manifiesto y los pesos son los del mismo
paquete. El pequeño `preprocess.onnx` ya viene en la rama. El origen elegido se
registra como ASSETS_EVF_SAM2 o IMPORTED_EVF_MODELS. Un error de assets no cambia
al modelo importado, y un fallo de EVF no sustituye el resultado por SAM2 Tiny.

## Salidas de cada captura

En Android 10 o superior, `Pictures/PrecalDNP/DEBUG` contiene:
- `EVF_<captura>_FULL_MASK.png`: máscara binaria en coordenadas de la foto completa.
- `EVF_<captura>_FULL_RGB.png`: superposición de vista previa, máximo 1400 px.
- `EVF_<captura>_OD_MASK/RGB.png` y OI: recortes usando las ROI oculares existentes.
- `EVF_<captura>_A1/A2/A3_MASK256.png`: las tres alternativas del decoder.

El JSON `EVF_<captura>_AUDIT.json` se guarda en `Documents/PrecalDNP/DEBUG`:
fuente de píxeles, dimensiones, ROI, origen/hashes de modelos, entradas y salidas
de cada etapa, tiempos, muestras de heap nativo, scores y candidato seleccionado.
El log usa `EVF_CAPTURE3250` y `EVF_CAPTURE_RESULT3250`. En Android anterior a 10,
los archivos quedan en la carpeta externa privada `evf_capture` de la app.

El preprocesado se ejecuta mediante un ONNX pequeño con entrada RGB uint8 HWC,
generada desde los píxeles actuales del Bitmap; produce las entradas 1024x1024
y 224x224 del modelo. La imagen ya viene orientada por FACE: no se vuelve a
aplicar EXIF, espejado, frontalización ni otro recorte a la entrada.

La batería SAM2 por puntos deja de ejecutarse en cada FACE; su implementación
permanece en el repositorio. RGB y Precal mantienen sus caminos. La máscara EVF
es región de anteojos, no INNER validado: todavía no autoriza FIL, escala o DNP.
Si faltan modelos o falla EVF se guarda el error y se interrumpe esa captura,
sin continuar con otro modelo.

## Verificación y límites

Los dos módulos nuevos compilaron aisladamente con Kotlin 2.0.21, Android 14 y
ORT 1.24.2. La compilación del APK completo y la prueba física quedan pendientes.
No se afirma precisión óptica ni rendimiento de teléfono.

Fuentes: https://github.com/hustvl/EVF-SAM y
https://huggingface.co/YxZhang/evf-sam2-multitask.
