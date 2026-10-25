# Puente crudo y autoridad monocular

Contrato confirmado por Diego el 25-10-2026: retirar por ahora el 0,50 mm por lado del puente y evaluar el crudo; la pupila real referencia las métricas del ojo con evidencia válida; el espejo XY sirve exclusivamente para el puente. La ausencia de pupila no invalida por sí misma una geometría observada.

Separar el ajuste que puede aportar métricas del que aporta geometría al puente. Mantener la transformación XY existente, identificada como sintética, sin promover el ojo reconstruido a válido. Las métricas oculares nunca deben consumir el ajuste del puente. El BOX manual debe conservar esa distinción y dejar de aplicar la compensación del puente.

Enfoque: salida explícita de puente en el selector V10 y entrada separada en el calculador de métricas. Cambiar solo los números o borrar el espejo completo no cumplirían el contrato: el primer enfoque conservaría autoridad sintética y el segundo perdería el puente autorizado.

No se introducen umbrales nuevos, nuevas referencias anatómicas, cambios del algoritmo XY ni una conversión nueva de Z a mm. Siguen pendientes de consulta el registro Precal–RGB sin línea de dos pupilas y el criterio final cuantitativo de evidencia sólida en V10. Este cambio no declara resueltos esos pendientes ni la totalidad del experimento.


Salida compartida: el puente crudo se usa en pantalla, texto, tabla/proyección PDF y DBL/MPD del OMA; la hipótesis2Z se identifica aparte en pantalla/PDF. El nombre del OMA incluye RAW_XY_ESTIMATE cuando depende del espejo, sin introducir etiquetas OMA privadas. Si se renombra el archivo, puede perderse esa advertencia. La generación final PDF requiere comprobación en dispositivo; el dibujo de impresión sí se inspeccionó mediante el mismo código Android.
