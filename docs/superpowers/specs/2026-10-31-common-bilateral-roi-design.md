# ROI bilateral común para WorkMask, RGB y Precal

Solicitud aprobada en la conversación: trabajar todo lo relativo a la comparación
sobre el ROI bilateral que ya existe, a resolución original. Reutilizar el
constructor midline/pupilas/FIL de FACE, incluida su política actual de ancho;
no crear otro ROI desde WorkMask ni normalizar Precal al tamaño de una caja.

Se recorta RGB una sola vez. GrabCut, scores Di Zenzo, Lab, muestras proyectadas,
contactos del puente y diagnósticos de correspondencia comparten ese bitmap y
el mismo origen global. Precal/FIL conserva mm y colocaciones de origen; una
pose común proyecta sus puntos al ROI y la inversa incorpora su desplazamiento.
P99 se recalcula en este ROI; se mantienen la fórmula y los demás filtros.

Alternativas consideradas: conservar el ROI propio de WorkMask (no cumple la
solicitud), o alimentar el camino activo con el ROI bilateral existente (elegida
expresamente por el usuario). No se cambian trazado FIL, ajustes manuales,
compensaciones Z, aceptación experimental ni algoritmo de registro.

El RGB del ROI se guarda sin máscara además de los binarios y dibujos existentes.
La auditoría registra origen del ROI, dimensiones, escala de píxel 1, P99 y umbral
Lab para revisar el cambio de evidencia en una captura real. ROI inválido falla
explícitamente; no hay recorte alternativo ni reescalado silencioso.
