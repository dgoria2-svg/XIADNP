# FACE activo: WorkMask -> RGB -> Precal -> medidas

La rama usa exclusivamente `WorkMaskPrecalMatch3250` tras landmarks y asignación
de pupilas. No ejecuta la proyección anterior, comparaciones, barridos radiales,
EdgeMap gris, ni el trabajo ONNX de Tiny/EVF. Sus implementaciones quedan en el
repositorio para que el experimento sea reversible.

1. GrabCut conserva las reglas de la workMask antigua; devuelve sus datos sin
   exportar los tres dibujos anteriores.
2. Los gradientes Di Zenzo y el residual/transición Lab se calculan sobre RGB
   original. WorkMask selecciona después la evidencia: no se fabrica un borde
   negro en su límite. Ojos se excluyen y cejas conservan el tratamiento ambiguo.
3. Se proyecta la evidencia observada `fitBinaryUri3250` de Precal y se busca
   dónde coincide con el RGB dentro de WorkMask. No hay IoU, comparación de áreas
   ni ajuste contra la frontera verde. La semilla alinea el punto medio de los
   contactos nasales observados de Precal con la midline oficial de los ROI, en
   `bridgeRowYpxGlobalForRoi`. La escala inicial es el cociente entre distancia
   pupilar en la foto y distancia entre centros de FIL en Precal. Es una estimación
   de arranque: no supone que las pupilas coincidan con esos centros ni calibra las
   medidas. Se prueban escalas comunes 0,70/0,85/1,00/1,20/1,40 de esa estimación;
   la escala final se busca por coincidencias RGB. Ni la caja de WorkMask ni la caja
   de bordes RGB filtrados por ella aportan centro o escala inicial. El arranque
   queda en `phase=SEED` y en `seedSourceToRoiAffine2x3` del JSON.
   La función maximiza coincidencias positivas, balanceadas por sectores, con
   recompensa `(1-(distancia/radio)^2)^2` dentro del radio y cero fuera. Fragmentos
   ausentes o lejanos no ejercen atracción mediante su distancia. La tolerancia
   baja de 1,5 a 0,35 mm equivalentes durante la búsqueda (mínimo final 1 px).
   Hay una transformación común para ambos aros: traslación, rotación y escala
   uniforme inicial. Se permite X/Y diferente si mejora el soporte al menos 3%
   relativo y 0,01 absoluto, comparando al mismo radio final para ambas poses.
   El encaje del frente no tiene traslación ni escala independientes por ojo.
   Las dimensiones originales del FIL en mm se conservan.
4. La misma transformación transporta ambos FIL, conservando sus ubicaciones
   en Precal. El FIL final entregado a FACE aporta las dimensiones compensadas;
   la compensación no se vuelve a aplicar como factor de salida.
5. Las medidas usan la transformación inversa hacia el plano de referencia de
   Precal y ambos FIL transportados con esa misma pose. La escala sale de la pose final
   sobre RGB: se transporta una unidad métrica en cada eje para obtener px/mm X/Y.
   No se divide una altura por la escala horizontal.

## Autoridad de pose: Precal completo

Los dos FIL conservan sus colocaciones y ángulos originales dentro de Precal.
La búsqueda ajusta la correspondencia del frente observado de Precal contra RGB:
una traslación, un giro y escalas X/Y comunes. Después se aplica esa misma matriz
a ambos FIL, sin otro giro, desplazamiento o ajuste por ojo.
`WorkMaskFilRotation3250.check3250` no se llama desde el camino activo; su archivo
queda fuera del flujo, de modo que sus límites +/-3 o +/-7 no intervienen.
Log `phase=FIL_POSE`; JSON `perEyeFilRotationEnabled=false` y
`filPoseSource=PRECAL_PLACEMENTS_COMMON_RGB_TRANSFORM`. Las métricas y el puente
usan exclusivamente esta pose común. El dibujo no muestra candidatos angulares
posteriores al encaje del frente.

## El puente es un control, no una constante de salida

La referencia en mm es `prior.bridgeGapMm3250`. Se buscan contactos RGB cerca
de los contactos INNER observados que definieron el boxing de Precal, transportados
con la pose registrada, y se convierte su separación
mediante la inversa. Se guarda referencia, observado y diferencia. Los píxeles del
cuerpo central del puente se excluyen del objetivo de registro. No se calibra con
el puente ni se sustituye el observado por la referencia. Los extremos del FIL
se guardan como diagnóstico separado; no reemplazan esos contactos observados.
La separación a la
altura pupilar no se publica como puente boxing. No se presupone que deba reducirse.

## Criterios experimentales explícitos

- Cobertura RGB >= 60% dentro de 0,35 mm equivalentes; >= 6 de 8 sectores por aro
  con cobertura sectorial >= 40%. No se exige coincidencia completa de Precal.
  El residual se informa únicamente sobre coincidencias; los tramos ausentes
  no forman parte de un error medio que tire del ajuste. La tolerancia final
  se fija desde la estimación independiente de arranque y no crece al agrandar una pose candidata.
- Una pose al límite del intervalo de búsqueda no autoriza medidas.
- El puente RGB requiere ambos contactos, buscados hasta 0,8 mm equivalentes;
  diferencia frente a Precal <= max(0,5 mm, 5% de la referencia).
- Pupila medida dentro del FIL registrado. Una pupila ausente no genera DNP.

Estos umbrales son de este ensayo, no validación clínica ni repetibilidad probada.
Si no se cumplen, se guarda el encaje REJECTED y las métricas quedan en NaN;
no se usa otro camino de cálculo como fallback.

Se guardan archivos separados en `Pictures/medirDNP`, con prefijo `WORKMATCH_<id>`:

- `_MASK_GRABCUT_RAW.png`: binario inmediatamente después de GrabCut, antes de
  cierre, apertura, selección de componentes, relleno y dilatación.
- `_MASK_WORK_FINAL.png`: WorkMask exacta que limita la evidencia RGB.
- `_INPUT_RGB.png`: RGB limitado por WorkMask.
- `_PRECAL_FIL.png`: máscara observada original de Precal con FIL y ángulos.
- `_RGB_MATCH.png`: evidencia RGB cian sobre negro, Precal magenta y coincidencias blancas.
- `_FIL_RGB.png`: ambos FIL de Precal transportados con la pose común sobre RGB
  atenuado, amarillo/verde según aceptación. Es la imagen que abre Results.
- `_IRIS_OD.png` y `_IRIS_OI.png`: una ampliación por ojo con datos disponibles;
  círculo cian = promedio actual de cinco landmarks, cruz blanca = central nativo.

No se exporta una lámina combinada ni `_MATCH.png`. Cada vista de ROI conserva
su tamaño y cabecera de 64 px, salvo los dos binarios de máscara: no tienen
cabecera ni reescalado y comparten las mismas coordenadas y dimensiones del ROI.
Ambos se guardan inmediatamente después de construir WorkMask, antes del match,
para que un fallo posterior también deje la pareja. Un error de exportación se
loguea y no cambia la máscara ni el cálculo. Log `phase=MASK_STAGES` registra
píxeles crudos/finales, añadidos y eliminados con el mismo identificador.
Las ampliaciones del iris son independientes,
512x384, con interpolación visual desactivada. El JSON conserva coordenadas ROI
sin cabeceras y enumera los archivos producidos. No se borran capturas anteriores.
`_AUDIT.json` se guarda en `Download/medirDNP`; log general `WORKMATCH3250`.

Los números candidatos DNP, alturas, PN y diámetros se guardan en
`candidateMetrics` del JSON; DNP y alturas también se muestran en `_FIL_RGB.png`.
El log `WORKMATCH_METRICS3250` registra esos valores con `accepted` y el motivo.
Si el encaje está rechazado, son diagnósticos NO VALIDADOS: las métricas oficiales
siguen en NaN. El puente observado no se sustituye por la separación geométrica
entre FIL ni por su referencia.

La comparación del iris conserva las parejas al ordenar visualmente 468/473.
Registra separación px y componentes mm con la inversa de la pose final;
si el encaje no está aceptado, esa escala es provisional.
Log `IRIS_CENTER_AUDIT3250`; JSON `irisCenterChecks`. Se omiten ojos declarados
ausentes. Estas alternativas no cambian pupilas usadas, DNP, versión de MediaPipe
ni modelo. El reflejo del flash no define el centro.

La compilación completa y la evaluación física/repetibilidad quedan para el
teléfono, conforme a la instrucción del usuario. La compilación aislada de los
módulos nuevos solo verifica tipos y sintaxis.

## Continuidad de WorkMask: alcance de esta corrección

Esta corrección cambia el anclaje y la escala inicial del match; no recorta ni
reconstruye GrabCut. Una fuga todavía puede añadir ruido RGB o una máscara corta
puede ocultar evidencia verdadera. Por eso no se promete un encaje válido solo
por corregir el arranque; siguen vigentes los controles de soporte y puente.

Propuesta para el próximo control de máscara: continuidad de los extremos por
filas, comparados respecto de la midline con tolerancia de pose. El óvalo facial
con margen sirve de límite lateral, pero incluye la mejilla y no evita una fuga
hacia abajo. No se fuerza simetría bilateral ni se convierte el límite anatómico
en borde del aro. No se implementa todavía un recorte por landmarks.
