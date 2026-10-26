# Calibración del círculo como Jugoprex

Petición de Diego: «dejalo como en jugoprex, saca el otsu del camino» después de comparar ambos detectores.

La rama `experiment/precal-rgb-normalized-vertex-20261024` de XIADNP utiliza Otsu local en una corona y Sobel para el círculo central. Se sustituye esa detección por los métodos exactos `detectCircleRectified3250`, `radialSweep3250` y `matToU83250` de `dgoria2-svg/precaldemolens`, `test-jugoprex`, commit `b6fd50bc08e3db21deecd138fb1bf3b56f9fd3d9`.

Enfoque elegido explícitamente por el usuario: Hough + Canny + barrido radial y mediana, incluidos sus parámetros y selección del borde más cercano al radio Hough. Una nueva búsqueda por centro del trazo cambiaría el algoritmo solicitado; conservar Otsu como respaldo incumpliría su retiro. No se agrega ninguna de esas alternativas.

La escala sigue siendo diámetro detectado / 100 mm; los marcadores conservan su homografía y comprobaciones actuales. Se mantienen sus umbrales de aceptación y el rechazo existente cuando no hay círculo aceptable. El detector Otsu, sus auxiliares exclusivos y referencias/logs asociados se retiran. Un log identificará el método importado y radio, cobertura y MAD.

La captura FIL sigue sin flash y el frente conserva su captura independiente. El trazador EdgeMap, la composición única Precal–RGB, la escala V8/V9, V10 rígido y las métricas de Z no cambian. No se modifica el repositorio Demolens ni se incorporan sus auditorías laterales: aquí se iguala el recorrido métrico del círculo central.

La equivalencia de código y las pruebas de barrido son verificables sin paciente. La repetibilidad física frente a cambios de iluminación necesita capturas reales; quitar Otsu no es una garantía de inmunidad fotométrica.

## Procedencia comprobada

Los tres cuerpos copiados son idénticos a la referencia. SHA-256 de cada método completo:

```json
{
  "detectCircleRectified3250": "6d46683a30d930eb3f479b878699a6b8cc2eac2b9f6b06349a630ed1fd5b3c3d",
  "radialSweep3250": "5050db407a57298eb40eabe58add66fbaa8fa24d4cec7a392e2621b35b6e8da0",
  "matToU83250": "1a20e58186f0a1d533a235ba1c52bcf3f2bc455bb29c7db7bfc993c41058d804"
}
```
