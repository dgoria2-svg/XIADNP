# ROI de búsqueda desde pupilas y Guess

El usuario fija ancho nominal 180 mm y altura máxima nominal 80 mm, con 35% arriba
y 65% abajo de la línea pupilar. La entrada de WorkMask/RGB se recorta primero.
El ROI no depende de HBOX/VBOX, Precal, límites del FIL ni otro factor 0.90.

La ventana rectangular se centra en X en el punto medio de las pupilas; su Y de
referencia es el punto medio de la línea pupilar. Mantiene los ejes originales de
la captura, sin rotar ni interpolar píxeles. Guess = abs(OI.x - OD.x) / 65, sin
reemplazos ni pisos/techos de escala: no representa una calibración métrica.
Dimensiones solicitadas: round(180*Guess), round(80*Guess); 35/65 corresponden a
28/52 mm nominales. Los límites se cubren con floor/ceil; puede agregarse
hasta un píxel por eje por rasterización. Los límites se intersectan con
la foto, sin desplazar o ampliar la ventana para compensar lo que queda fuera.
Se registran geometría solicitada/efectiva, Guess y clipping.

Se eligió la ventana nominal explícita solicitada. Restaurar un constructor que
usa FIL o inventar un tamaño en píxeles fijo no cumple el contrato. Se mantiene
la semilla espejada existente para monocular, señalándola como guía de búsqueda;
no se crea una segunda pupila métrica. Semillas inválidas, coincidentes o ROI
vacío fallan explícitamente.

Sólo cambia el ROI del camino activo WorkMatch. WorkMask, RGB, P99 y comparación
siguen consumiendo el mismo bitmap. Se preservan pose/inversa física, métricas,
manual, guardas de puente, iris y Z. Los constructores históricos quedan en su
camino legado. Los logs/JSON identifican PUPIL_GUESS_180X80_35_65.
