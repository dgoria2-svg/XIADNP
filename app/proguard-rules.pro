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

# CRASH REAL 2026-11-17 10:36:17 al abrir ManualBoxActivity3250 desde
# ResultsActivity: Intent.getParcelableExtra(EXTRA_ORIGINAL_RESULT_3250,
# MeasurementResult::class.java) -> Parcel.readParcelableCreatorInternal
# NPE getEnclosingClass()==null, provocado por optimizacion de CREATOR R8.
# MeasurementResult es @Parcelize: Kotlin genera una clase Creator anidada.
# Evitar renombrado/merge/inlining de la clase y de su creador.
# PrecalMetrics tambien es @Parcelize y circula entre Activities: proteger
# su creador de la misma forma ANTES de la siguiente transicion.
# Son los tres Parcelable del modelo; NO proteger todo com.dg.precaldnp.
-keep class com.dg.precaldnp.model.MeasurementResult { *; }
-keep class com.dg.precaldnp.model.MeasurementResult$* { *; }
-keep class com.dg.precaldnp.model.PrecalMetrics { *; }
-keep class com.dg.precaldnp.model.PrecalMetrics$* { *; }

# Las Activity declaradas en Manifest, las APIs del SDK y los JNI de
# dependencias oficiales deben conservarse mediante reglas del SDK / AAR.
# Si faltan clases, analizar missing_rules.txt y el fallo concreto antes
# de anadir una regla especifica.

# MediaPipe Tasks 0.10.26 / Protobuf Lite: R8 elimina o renombra campos
# consultados por reflexion durante FaceLandmarker.createFromOptions().
# Evidencia fisica 2026-11-16 17:21:10:
# "Field platform_ for t6.b0 not found" al abrir la medicion DNP.
# Reglas recomendadas por Google MediaPipe issue #5514 y Protobuf java/lite.md.
# Mantener miembros de mensajes generados, sin impedir la ofuscacion de
# todo el motor optico ni introducir -dontwarn generales.
-keep class com.google.mediapipe.proto.** { *; }
-keep class * extends com.google.protobuf.GeneratedMessageLite { *; }
-keep class com.google.common.flogger.** { *; }

# SIGABRT real 2026-11-16 19:32:23 tras inicializacion correcta de
# FaceLandmarker IMAGE y VIDEO: JNI PacketCreator.nativeCreateProto no encuentra
# String typeName en ProtoUtil$SerializedMessage (NoSuchFieldError).
# Fuente OFICIAL MediaPipe: mediapipe/java/com/google/mediapipe/framework/proguard.pgcfg
# https://github.com/google-ai-edge/mediapipe/blob/master/mediapipe/java/com/google/mediapipe/framework/proguard.pgcfg
# C++ accede por nombre a campos/metodos Java; R8 no detecta esos accesos.
# Mantener contrato JNI de framework; no tocar pipeline ni desactivar R8.
-keep public interface com.google.mediapipe.framework.* {
    public *;
}
-keep public class com.google.mediapipe.framework.Packet {
    public static *** create(***);
    public long getNativeHandle();
    public void release();
}
-keep public class com.google.mediapipe.framework.PacketCreator {
    *** releaseWithSyncToken(...);
}
-keep public class com.google.mediapipe.framework.MediaPipeException {
    <init>(int, byte[]);
}
-keep class com.google.mediapipe.framework.ProtoUtil$SerializedMessage { *; }
