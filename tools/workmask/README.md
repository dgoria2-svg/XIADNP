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
   ni ajuste contra la frontera verde. La semilla sale del soporte RGB y la escala
   inicial usa su ancho: la altura de WorkMask no determina escala.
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
   Precal y el FIL final seleccionado por ojo. La escala sale de la pose final
   sobre RGB: se transporta una unidad métrica en cada eje para obtener px/mm X/Y.
   No se divide una altura por la escala horizontal.

## Validación angular del FIL por ojo

Después del registro común, `WorkMaskFilRotation3250` busca un giro residual
por FIL alrededor de su centro de Precal. No cambia centros, escala común ni
contactos del puente. Rango experimental +/-3 grados en el plano fuente, paso
0,1 y refinamiento 0,02. La transformación común (incluido espejo/anisotropía)
se aplica después de ese giro; el delta indicado es del plano de Precal.
Se conserva la pose original y se registra el candidato. Solo se aplica si
mejora el soporte RGB >3% y >0,01 absoluto, alcanza 60% de cobertura y 6 sectores,
no pierde cobertura y no queda al límite angular. En otro caso se muestra como
prueba discontinua, sin incorporarlo a las métricas. Los criterios del frente,
puente y pupilas siguen siendo obligatorios para publicar medidas.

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
  se fija desde la semilla RGB y no crece al agrandar una pose candidata.
- Una pose al límite del intervalo de búsqueda no autoriza medidas.
- El puente RGB requiere ambos contactos, buscados hasta 0,8 mm equivalentes;
  diferencia frente a Precal <= max(0,5 mm, 5% de la referencia).
- Pupila medida dentro del FIL registrado. Una pupila ausente no genera DNP.

Estos umbrales son de este ensayo, no validación clínica ni repetibilidad probada.
Si no se cumplen, se guarda el encaje REJECTED y las métricas quedan en NaN;
no se usa otro camino de cálculo como fallback.

Solo se guardan `WORKMATCH_<id>_INPUT_RGB.png` y `_MATCH.png` en
`Pictures/medirDNP`; `_AUDIT.json` en `Download/medirDNP`. Log: `WORKMATCH3250`.
MATCH contiene tres paneles, sin aumentar el número de archivos:
1. Máscara observada original de Precal con su colocación original de FIL amarillo
   y ángulos por ojo, para comprobar el encaje en la referencia.
2. Evidencia RGB cian sobre negro; muestras de Precal magenta; coincidencias
   blancas. El frente conserva la transformación común.
3. RGB limitado por WorkMask y atenuado, FIL original gris y seleccionado
   amarillo/verde; candidato sin aplicar naranja discontinuo; pupilas cian.
   Se indican giro candidato/aplicado por ojo, escala final X/Y y control de puente.
Cada panel lleva cabecera de 64 px. El JSON conserva coordenadas ROI sin cabeceras,
describe los paneles y guarda las verificaciones angulares y la matriz fuente->ROI.

MATCH añade al final una fila de ampliaciones del iris, sin otro archivo PNG:
circulo cian = promedio actual de 5 landmarks; cruz blanca = landmark central
nativo (468/473, conservando su asociación durante el ordenamiento visual).
Se registra la separación px y sus componentes mm mediante la inversa de la pose
final; si el encaje no está aceptado, esa escala queda marcada como provisional.
Log `IRIS_CENTER_AUDIT3250`; JSON `irisCenterChecks`. Se omiten ojos declarados
ausentes. Estas alternativas son diagnósticas: no cambian pupilas usadas, DNP,
versión de MediaPipe ni modelo. El reflejo del flash no define el centro.

La compilación completa y la evaluación física/repetibilidad quedan para el
teléfono, conforme a la instrucción del usuario. La compilación aislada de los
módulos nuevos solo verifica tipos y sintaxis.
