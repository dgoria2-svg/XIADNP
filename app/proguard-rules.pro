# Precal DNP — R8 experimental (solo experiment/release-r8-v102-20261116)
# Sin reglas globales como -keep class com.dg.precaldnp.** { *; }:
# esas reglas impedirian optimizar y ocultarian problemas de uso dinamico.
#
# Incluir posiciones en stack traces; conservar mapping.txt por cada AAB.
-keepattributes SourceFile,LineNumberTable,InnerClasses,EnclosingMethod

# CRASH REAL 2026-11-16 17:00:38: segundo getParcelableExtra tipado de
# ShapeTraceResult (ResultsPrecal -> DnpFaceCaptureActivity:299).
# Android 13 / Parcel.readParcelableCreatorInternal usa, si el CREATOR esta
# cacheado, creator.getClass().getEnclosingClass() para validar el tipo.
# R8 habia eliminado/reorganizado la metadata de anidamiento del companion
# object CREATOR, devolviendo null y provocando NPE en isAssignableFrom.
# Conservar SOLO el par de clases implicadas; sin afectar FIL/DNP/mediciones.
-keep class com.dg.precaldnp.model.ShapeTraceResult { *; }
-keep class com.dg.precaldnp.model.ShapeTraceResult$CREATOR { *; }

# Las Activity declaradas en Manifest, las APIs del SDK y los JNI de
# dependencias oficiales deben conservarse mediante reglas del SDK / AAR.
# Si faltan clases, analizar missing_rules.txt y el fallo concreto antes
# de anadir una regla especifica.
