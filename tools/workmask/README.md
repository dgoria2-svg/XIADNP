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
3. Se registra la máscara observada `fitBinaryUri3250` de Precal sobre esta
   evidencia. Hay una transformación común para ambos aros: traslación,
   rotación y escala uniforme inicial. Se permite X/Y diferente solo si mejora
   el costo al menos 3% y 0,05 mm equivalentes de imagen. No hay ajuste por ojo.
4. La misma transformación transporta ambos FIL, conservando sus ubicaciones
   en Precal. El FIL final entregado a FACE aporta las dimensiones compensadas;
   la compensación no se vuelve a aplicar como factor de salida.
5. Las medidas usan la transformación inversa hacia el plano de referencia de
   Precal y su px/mm. No se divide una altura por la escala horizontal.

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
  con cobertura sectorial >= 40%; residual medio truncado <= 0,65 mm equivalentes.
- Una pose al límite del intervalo de búsqueda no autoriza medidas.
- El puente RGB requiere ambos contactos, buscados hasta 0,8 mm equivalentes;
  diferencia frente a Precal <= max(0,5 mm, 5% de la referencia).
- Pupila medida dentro del FIL registrado. Una pupila ausente no genera DNP.

Estos umbrales son de este ensayo, no validación clínica ni repetibilidad probada.
Si no se cumplen, se guarda el encaje REJECTED y las métricas quedan en NaN;
no se usa otro camino de cálculo como fallback.

Solo se guardan `WORKMATCH_<id>_INPUT_RGB.png` y `_MATCH.png` en
`Pictures/medirDNP`; `_AUDIT.json` en `Download/medirDNP`. Log: `WORKMATCH3250`.
Magenta: puntos de máscara Precal proyectada; FIL verde cuando se acepta,
amarillo cuando se rechaza; cian: pupilas reales; naranja: contactos del puente.
El dibujo MATCH lleva cabecera de 64 px; el JSON contiene coordenadas ROI sin
esa cabecera y la matriz fuente->ROI.

La compilación completa y la evaluación física/repetibilidad quedan para el
teléfono, conforme a la instrucción del usuario. La compilación aislada de los
módulos nuevos solo verifica tipos y sintaxis.
