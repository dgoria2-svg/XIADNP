@file:Suppress("DEPRECATION")

import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest

import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.parcelize)
}

android {
    namespace = "com.dg.precaldnp"
    compileSdk = rootProject.extra["compileSdkVersion"] as Int

    androidResources {
        generateLocaleConfig = true
        noCompress += "onnx"
    }

    defaultConfig {
        applicationId = "com.dg.precaldnp"
        minSdk = 29
        targetSdk = 36 // Google Play: obligatorio desde 31/08/2026. Solo metadata Android.
        versionCode = 1
        versionName = "1.0.0"
        vectorDrawables { useSupportLibrary = true }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            isDebuggable = true
            isPseudoLocalesEnabled = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures { viewBinding = true }

    packaging {
        resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" }
        jniLibs { useLegacyPackaging = false }
    }

}

// ✅ Toolchain + jvmTarget 17 (para Kotlin)
kotlin { jvmToolchain(17) }

tasks.withType<KotlinCompile>().configureEach {
    compilerOptions { jvmTarget.set(JvmTarget.JVM_17) }
}


dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    implementation("com.android.billingclient:billing-ktx:9.1.0")
    // ⚠️ Importante: NO mezcles "libs.androidx.camera.*" con strings con versión distinta.
    // Elegí uno solo (catálogo o hardcode) y que TODAS las camera-* tengan la MISMA versión.

    implementation("androidx.camera:camera-core:1.5.3")
    implementation("androidx.camera:camera-camera2:1.5.3")
    implementation("androidx.camera:camera-lifecycle:1.5.3")
    implementation("androidx.camera:camera-view:1.5.3")
    implementation("androidx.camera:camera-video:1.5.3")
    implementation("androidx.camera:camera-extensions:1.5.3")

    implementation("com.microsoft.onnxruntime:onnxruntime-android:1.24.2")
    implementation(libs.androidx.constraintlayout)
    implementation("org.opencv:opencv:4.13.0")

    // ...el resto de tus deps

    implementation("androidx.core:core-ktx:1.17.0")
    implementation(libs.androidx.appcompat.v170)
    implementation("androidx.activity:activity-ktx:1.12.4")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation("androidx.annotation:annotation:1.9.1")
    implementation("androidx.concurrent:concurrent-futures-ktx:1.3.0")
    implementation("androidx.exifinterface:exifinterface:1.4.2")

    implementation(libs.tasks.vision)
    implementation(libs.face.detection)

    implementation("com.google.code.gson:gson:2.13.2")

    implementation(libs.material.v1120)
    implementation(libs.androidx.core.splashscreen)
    implementation(libs.androidx.remote.creation.compose)
    implementation(libs.androidx.ui.geometry)
}


/**
 * Embed the unmodified EfficientSAM Tiny ONNX pair in the APK/AAB assets.
 * Download occurs on the build PC only, NEVER on the customer's phone.
 * Pin to upstream revision and verify SHA-256 before packaging.
 */
val efficientSamModelsDir = layout.projectDirectory.dir("src/main/assets/efficientsam_tiny")
val prepareEfficientSamTinyModels = tasks.register("prepareEfficientSamTinyModels") {
    group = "model assets"
    description = "Download and verify EfficientSAM Tiny ONNX models for offline APK packaging."
    val assetsDir = efficientSamModelsDir.asFile
    outputs.dir(assetsDir)
    doLast {
        assetsDir.mkdirs()
        val revision = "1cf49585c39567bfc49e991ab8eb31f491ad4877"
        val models = mapOf(
            "efficientsam_ti_encoder.onnx" to "84ed466ffcc5c1f8d08409bc34a23bb364ab2c15e402cb12d4335a42be0e0951",
            "efficientsam_ti_decoder.onnx" to "a62f8fa5ea080447c0689418d69e58f1e83e0b7adf9c142e2bd9bcc8045c0b11"
        )
        for ((name, expected) in models) {
            val target = File(assetsDir, name)
            fun digest(file: File): String {
                val md = MessageDigest.getInstance("SHA-256")
                file.inputStream().buffered().use { input ->
                    val block = ByteArray(1024 * 1024)
                    while (true) {
                        val size = input.read(block)
                        if (size < 0) break
                        md.update(block, 0, size)
                    }
                }
                return md.digest().joinToString("") { "%02x".format(it) }
            }
            if (!target.exists() || digest(target) != expected) {
                val partial = File(assetsDir, "$name.part")
                partial.delete()
                val source = URI(
                    "https://huggingface.co/yunyangx/EfficientSAM/resolve/$revision/$name"
                ).toURL()
                source.openConnection().apply {
                    connectTimeout = 30000
                    readTimeout = 120000
                }.getInputStream().use { input ->
                    partial.outputStream().buffered().use { output -> input.copyTo(output) }
                }
                check(digest(partial) == expected) { "EfficientSAM integrity mismatch: $name" }
                Files.move(
                    partial.toPath(), target.toPath(),
                    StandardCopyOption.REPLACE_EXISTING
                )
            }
            check(digest(target) == expected) { "EfficientSAM assets invalid: $name" }
        }
    }
}
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
    dependsOn(prepareEfficientSamTinyModels)
}
