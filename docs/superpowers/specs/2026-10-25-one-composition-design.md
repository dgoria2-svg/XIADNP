# Una composición Precal–RGB para todo el recorrido

Diego exige una sola composición de evidencia y una sola extracción de polilíneas por ROI, compartida por V8, V9 y V10. Los dos ROI son vistas por ojo de esa composición; no autorizan fuentes alternativas. Retirar el RGB#11 independiente de V10 y del BOX manual. No cambiar escalas, pose buscada, tolerancias, aceptación física, Z ni geometría del espejo.

Implementación: las listas oficiales ya extraídas alimentan todas las llamadas al solver V10, incluida la comparación con semilla V8. El solver deja de aceptar binarios alternativos y elimina su barrido binario. El recorte manual conserva el binario de la misma composición para visualización/persistencia. La extracción requiere composición y pose presentes; no ofrece un callback heredado.

Sesiones manuales: identificar explícitamente la composición en un esquema nuevo y rechazar sesiones antiguas de fuente desconocida/RGB#11 con aviso al usuario; no reconstruir ni sustituir su evidencia. Se conserva el formato de puntos/ROI y la matemática del BOX.

Alternativa descartada: pasar el binario compuesto a la entrada RGB#11 mantendría dos autoridades (polilíneas vs píxeles) y una interfaz para sustituirlas. Se elimina esa opción.

Límites: el registro monocular y el criterio físico final de aceptación de V10 continúan pendientes; esta corrección de fuente no los resuelve.
