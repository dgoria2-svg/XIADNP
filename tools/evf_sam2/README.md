# EVF-SAM2 completo: prueba local en Android

Estado: prueba experimental aislada. Modelo convertido y comparado en CPU con
el código oficial; clase Kotlin compilada aisladamente. Pendiente APK completo
y ejecución física en Android. No autoriza mediciones ópticas.

Se mantienen SAM2-Large y BEIT-3-Large del checkpoint
`YxZhang/evf-sam2-multitask` (898444594 parámetros). No se usa MobileSAM ni INT8.
El texto fijo es `eyeglass`, sin el prefijo `[semantic]`, como en la prueba web.
El componente visual y el decoder usan FP32. BEIT-3 conserva FP16 del checkpoint.
La primera exportación visual FP16 produjo NaN en ORT CPU y fue descartada.

## Probar en el teléfono

1. Cambiar a la rama `experiment/evf-sam2-native-20261029`, compilar e instalar
   la app con Android Studio. Aparece una entrada adicional: **EVF-SAM2 prueba**.
2. Descargar las cuatro partes `EVF_SAM2_ANDROID_20261029.zip.001` a `.004`
   y ponerlas juntas en una carpeta dentro de Descargas del teléfono. No renombrar
   ni descomprimir las partes: la app las lee en secuencia y extrae el paquete.
   Es una división del archivo para transporte; no cambia los modelos.
   También se admite importar la carpeta completa ya descomprimida con
   `manifest.json`, los tres ONNX y los cuatro archivos de datos/foto de referencia.
3. Abrir **EVF-SAM2 prueba**, tocar **Importar carpeta EVF** y seleccionar esa carpeta.
   Esperar a que termine la copia de todos los archivos.
4. Tocar **Ejecutar prueba local**. Se verifica SHA-256, se ejecutan las tres partes
   secuencialmente en CPU y se muestra la máscara sobre la foto de referencia.
5. El log `EVF_PROBE3250` registra el proceso y los errores. Se guardan
   `android_result.json` y `android_overlay.png` en la carpeta externa privada
   `files/evf_probe` de la app. Compartir ese log para revisar el resultado.

La pantalla utiliza la misma foto suministrada, ya preparada en dos tensores.
Esto verifica primero la ejecución del modelo en Android sin introducir un nuevo
preprocesado Kotlin. Todavía no captura otra foto ni conecta EVF al pipeline FACE.
Todo corre localmente; no añade permisos de red. No modifica SAM2 previo, RGB,
Precal, FIL, escala ni resultados de medición.

Las sesiones se cierran entre componentes. Se registran carga, ejecución y una
muestra del heap nativo por componente; esa muestra no representa el pico real
de memoria del proceso. La coincidencia de máscara es contra ONNX CPU con los
mismos tensores, no una medida de exactitud anatómica u óptica.

## Conversión y comparación

Código oficial fijado en `hustvl/EVF-SAM` commit
`9935dc52571678b806830821b3ddeacb30e7af07`.
Checkpoint fijado en revisión `df3644009016a4f62d13c02f3f8fb6c9bbf94310`.
El paquete contiene un manifiesto con hashes de todos los archivos.

La foto se orientó mediante EXIF antes de generar ambos tensores. Se emplearon
las funciones oficiales `sam_preprocess(..., model_type='sam2')` y
`beit3_preprocess(..., 224)`. La rama de imagen procesa 1024x1024; la multimodal,
224x224. El tokenizer oficial produce `[0,1365,20370,2]` para `eyeglass`.

La comparación completa con inferencia oficial FP32 CPU, sobre la foto vertical
4032x3024, obtuvo IoU de máscara 0.9999798819742489 y acuerdo por píxel
0.9999995079050139. Es validación de conversión en una foto, no validación de
segmentación del aro interior ni de desempeño en Android.

Los scripts `export_probe.py` y `photo_probe.py` permiten reproducir la conversión
desde un checkout oficial accesible en PYTHONPATH, un checkpoint local en
`evf_checkpoint`, y el JPEG de referencia en `evf_probe/input_original.jpg`:

```bash
python tools/evf_sam2/export_probe.py --checkpoint evf_checkpoint --output evf_probe
python tools/evf_sam2/export_probe.py --checkpoint evf_checkpoint --output evf_probe --component sam
python tools/evf_sam2/photo_probe.py
```

Entorno de referencia: PyTorch 2.5.1 CPU, torchvision 0.20.1, transformers 4.31.0,
timm 1.0.8, torchscale 0.2.0, ONNX 1.17.0, ONNX Runtime 1.24.2. El prompt exportado
no permite cambiar el texto sin reexportar. Los scripts conservan los tres
candidatos; la máscara mostrada usa el mayor score, como la demo oficial.

Fuentes y licencias:
- https://github.com/hustvl/EVF-SAM (Apache-2.0)
- https://huggingface.co/YxZhang/evf-sam2-multitask (Apache-2.0)
- https://huggingface.co/spaces/wondervictor/evf-sam2
- https://github.com/facebookresearch/sam2 (Apache-2.0)
- https://github.com/microsoft/unilm/tree/master/beit3 (MIT)
