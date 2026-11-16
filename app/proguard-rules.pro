# Precal DNP — R8 experimental (solo experiment/release-r8-v102-20261116)
# Sin reglas globales como -keep class com.dg.precaldnp.** { *; }:
# esas reglas impedirian optimizar y ocultarian problemas de uso dinamico.
#
# Incluir posiciones en stack traces; conservar mapping.txt por cada AAB.
-keepattributes SourceFile,LineNumberTable

# Las Activity declaradas en Manifest, las APIs del SDK y los JNI de
# dependencias oficiales deben conservarse mediante reglas del SDK / AAR.
# Si faltan clases, analizar missing_rules.txt y el fallo concreto antes
# de anadir una regla especifica.
