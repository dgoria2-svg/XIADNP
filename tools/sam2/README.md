# SAM2 en XIADNP: experimento de evidencia

La captura FACE ejecuta SAM2.1 Hiera Tiny mediante ONNX Runtime CPU sobre una
ROI compartida, construida con las ROI oculares existentes. Conserva RGB y los
diagnósticos previos. Sólo se ejecutan los ojos con pupila real; no se refleja un
ojo para inventar el otro. El retorno FACE_DIRECT_CUT existente sigue vigente.

Por ojo se ejecutan dos prompts: pupila sola y pupila con la caja de búsqueda
ocular existente. Se guardan las tres alternativas de cada prompt, sin elegir
ganadora ni modificar FIL, pose, escala o mediciones. En bilateral son 12 máscaras
y 12 superposiciones. Una caja de búsqueda no garantiza delimitar el lente.

## ROI general de FACE

El recorte horizontal se aplica una sola vez en `buildRoiAndRimSource3250`, antes
de entregar las ROI a los consumidores de FACE. Se toma la unión en píxeles de
las ROI originales, se conserva el 90% del ancho centrado y se intersecta cada
ROI ocular con esos límites laterales. Se mantienen la separación nasal entre
OD/OI, las alturas individuales y las coordenadas de la foto original.

Así EdgeMap, máscaras anatómicas, RGB, los consumidores del FIL y SAM comparten
las ROI reducidas. SAM ya no aplica otro factor 0.90: registra
`roiAdditionalWidthScale=1.0`. En bilateral, una unión de 951 x 326 px pasa a
856 x 326 px; los prompts efectivos de SAM coinciden con los del recorte local
anterior sobre la misma foto. En monocular SAM sigue ejecutando sólo el ojo con
pupila real y hereda su ROI general, sin construir evidencia del otro ojo.

La geometría inicial procede de `roiFromMidline40603250`: línea media, pupilas y
HBOX/VBOX del FIL con el px/mm de búsqueda. En la captura auditada ese px/mm viene
de la hipótesis legacy de 65 mm entre pupilas, no de una escala métrica validada.
Face Oval no construye este recorte. No se modifica la captura/calibración Precal
ni se reescala la fotografía; se limita la región de búsqueda de FACE.

Log `ROI_GENERAL_WIDTH3250`: unión previa, factor 0.90 y límites de ambas ROI.
Log `SAM2_INPUT_ROI3250`: entrada heredada, sin reducción adicional. Si una pupila
real queda fuera o una ROI queda vacía, la captura informa error explícito.

Se verificaron con las dos geometrías auditadas la inclusión de las pupilas,
conservación de alturas/separación nasal y equivalencia de las entradas y cajas
SAM bilaterales. Se revisó el diff. Pendientes: compilación del APK completo,
prueba física y evaluación de la evidencia de RGB/EdgeMap con la ROI reducida.

## Contrato de entrada oficial de SAM2.1

El encoder exportado recibe un tensor FP32 de 1 x 3 x 1024 x 1024. El recorte de
la fotografía puede ser rectangular: el predictor oficial recibe RGB en rango
0..255, lo convierte a tensor y aplica Resize((1024, 1024)) y normalización
ImageNet. Las coordenadas X/Y se escalan por ancho/alto, respectivamente; los
logits se interpolan de vuelta al tamaño original. No se cambia ese contrato al
reducir la ROI general. La imagen de entrada sigue siendo RGB fotográfico, sin
los dibujos de diagnóstico ni fondo blanco agregado.

Fuentes oficiales, mismo commit de los modelos exportados:
- https://github.com/facebookresearch/sam2/blob/2b90b9f5ceec907a1c18123530e92e794ad901a4/sam2/utils/transforms.py
- https://github.com/facebookresearch/sam2/blob/2b90b9f5ceec907a1c18123530e92e794ad901a4/sam2/sam2_image_predictor.py
- https://github.com/facebookresearch/sam2/blob/2b90b9f5ceec907a1c18123530e92e794ad901a4/sam2/configs/sam2.1/sam2.1_hiera_t.yaml

Este contrato no demuestra una ROI óptima de 850 px para monturas. El recorte
0.90 es un experimento solicitado. Falta comparar sobre las mismas fotografías
contexto bilateral frente a recorte por aro y distintos prompts, con referencias
del borde interior y tramos sin evidencia. El score de máscara no sustituye esa
validación. El predictor oficial trata un único clic como prompt ambiguo y ofrece
tres alternativas; los puntos, cajas y logits de una predicción previa son
entradas distintas. Nuestro decoder actual admite puntos/caja; no recibe logits
de máscara como prompt.

## Instalar y probar

1. Usar la rama `experiment/sam2-evidence-20261029`.
2. Descomprimir `sam2_android_models_20261029.zip` y copiar su carpeta `sam2`
   completa en `app/src/main/assets/`. Deben quedar `sam2/manifest.json`,
   `sam2/encoder.onnx` y `sam2/decoder.onnx`. Conservar también LICENSE.
3. Compilar e instalar como la app habitual. ONNX Runtime 1.24.2 ya es dependencia
   del proyecto; esta integración no cambia dependencias.
4. Ejecutar una captura FACE con pupila real. Ver imágenes `SAM2_*_MASK.png` y
   `SAM2_*_RGB.png` en `Pictures/PrecalDNP/DEBUG`; auditoría JSON en
   `Documents/PrecalDNP/DEBUG`. Logcat: `SAM2_EVIDENCE3250` y
   `SAM2_CAPTURE_RESULT3250`. Un error muestra toast, log y auditoría si el
   almacenamiento permite guardarla; no produce una máscara de reemplazo.

El módulo verifica tamaño y SHA256 de cada modelo. Copia los assets al directorio
privado versionado por hashes para abrir sesiones ORT por ruta. Se crea un encoder
por captura y se reutilizan sus features entre prompts. Las sesiones y tensores
se cierran al terminar. No requiere servidor ni descarga durante la captura.

Los modelos FP32 suman 125,926,129 bytes sin comprimir y se copian a almacenamiento
privado. El consumo máximo de RAM y la latencia Android aún no están medidos;
requieren una prueba física. El procesamiento corre en el worker de captura.

## Qué está verificado

- Compilación aislada de `Sam2Evidence3250.kt` con Kotlin 2.0.21, Android 14 y las
  clases de ONNX Runtime Android 1.24.2. No equivale a compilar el APK completo.
- Checker ONNX y comparación CPU ORT 1.24.2 contra referencia PyTorch independiente:
  prompts de uno y tres puntos, con coincidencia de signo de logits del 100% en
  el caso sintético; error de calidad máximo inferior a 0.000002.
- Preprocesamiento Kotlin frente a torchvision: error absoluto máximo inferior a
  0.000002 en una ampliación 485x230 y una reducción 1300x1100.
- Ejecución nativa SAM2 sobre dos imágenes derivadas existentes: fotografía facial
  y captura Precal de armazón translúcido sobre papel. 12 prompts, 36 alternativas.
  Los centros y cajas de esa exploración se marcaron manualmente; no son las ROI
  automáticas de Android. Las pruebas no tienen verdad de referencia ni permiten
  afirmar precisión óptica, subpíxel o milimétrica.

En la exploración, pupila sola puede segmentar el ojo y la cruz impresa sola puede
segmentar la cruz. Punto más caja ajustada produce candidatos visualmente más
próximos al hueco, pero no certifica INNER. El `predictedQuality` de SAM2 es una
estimación interna del modelo, no confianza metrológica. No hay ranking por edad
del método ni una victoria demostrada de SAM2.

## Cómo se reúne la investigación

| Componente | Evidencia o función | Límite que se conserva |
|---|---|---|
| GrabCut antiguo, `GlassesFrontMasker3250`, commit dnpapp `4552b57` | Región de trabajo basada en RGB | Su banda por erosión es geometría construida, no material observado |
| `RimDetectorBlock3250` / DT | Propuestas de arco y distancia a bordes | Un borde cercano puede ser pestaña, sombra o reflejo |
| RGB/Lab/Di Zenzo actual | Transiciones y material candidato en la foto | No certifica por sí solo el borde interior |
| SAM2 | Hipótesis de regiones condicionadas por prompts | Puede seleccionar ojo, cruz, lente o frente completo |
| Precal 2D / FIL, 800 radios a 0.45 grados | Forma métrica conocida para contrastar | El patrón no debe rellenar oclusión como si fuera evidencia |
| ROI y anatomía | Localización y veto de distractores | No aportan escala métrica ni observación de los tramos ocultos |
| Pose / Z facial | Prior de orientación | Z nativa MediaPipe no es distancia exacta en mm; dos Z no determinan la homografía de cada aro |

Esta entrega integra SAM2 como productor real dentro de la captura; no ejecuta
todavía una fusión automática de todos esos métodos. Se conservan sus identidades
para poder auditar desacuerdos. El siguiente ajuste debe contrastar cada tramo del
FIL proyectado con soporte fotográfico independiente y declarar tramos sin
evidencia. Una curva completa y un score alto no convierten esos tramos en medidos.

La correlación polar de 800 radios sirve como inicialización bajo origen polar
compatible y semejanza 2D. Perspectiva, origen desplazado, oclusión y simetrías
rompen ese modelo simple. No se activan escala por mínimos cuadrados sobre radios
interpolados ni corrección por Z ocular en este cambio.

## Reproducir los modelos

Repositorio oficial: https://github.com/facebookresearch/sam2, commit
`2b90b9f5ceec907a1c18123530e92e794ad901a4`. Checkpoint oficial
`sam2.1_hiera_tiny.pt`, SHA256 en `manifest.json`. Código y pesos oficiales se
distribuyen bajo Apache 2.0; se incluye LICENSE en el paquete.

Entorno: Python 3.12, torch 2.5.1 CPU, torchvision 0.20.1 CPU, onnx 1.17.0,
onnxruntime 1.24.2 y dependencias oficiales de SAM2. Instalar el checkout oficial
sin extensión CUDA (`SAM2_BUILD_CUDA=0 pip install -e .`). Después:

```bash
python tools/sam2/export_onnx.py --checkpoint /ruta/sam2.1_hiera_tiny.pt --output /ruta/sam2
```

El exportador verifica contra un modelo PyTorch cargado independientemente del
trazado y aborta si falla la equivalencia. `--validate-only` comprueba archivos ya
exportados. Exporta sólo el predictor de imagen; no incluye memoria de video.

Las fotografías, sus coordenadas y resultados particulares no se publican en el
repositorio. El paquete privado de resultados conserva máscaras, logits,
parámetros y hashes de procedencia. Sus replays GrabCut/RGB son exploratorios:
ROI externa, normalización RGB del recorte y sin veto anatómico; no son un
benchmark byte a byte del Android actual.

