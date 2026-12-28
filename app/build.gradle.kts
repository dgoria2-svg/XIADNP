@file:Suppress("DEPRECATION")


import java.io.File
import java.net.URI
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.security.MessageDigest
import java.util.Properties
import org.gradle.api.DefaultTask
import org.gradle.api.file.DirectoryProperty
import org.gradle.api.tasks.OutputDirectory
import org.gradle.api.tasks.TaskAction
import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.parcelize)
}

val localProperties3250 = Properties().apply {
    rootProject.file("local.properties").takeIf { it.isFile }?.inputStream()?.use { input3250 -> load(input3250) }
}
val firebaseWebClientId3250 = providers.gradleProperty("firebaseWebClientId")
    .orElse(providers.environmentVariable("FIREBASE_WEB_CLIENT_ID"))
    .orElse(localProperties3250.getProperty("firebaseWebClientId") ?: "94033472028-8714lh5si5jdqgql1kps31rrk02jl9nq.apps.googleusercontent.com")
    .get()

android {
    namespace = "com.dg.precaldnp"
    compileSdk = rootProject.extra["compileSdkVersion"] as Int

    androidResources {
        generateLocaleConfig = true
    }

    defaultConfig {
        applicationId = "com.dg.precaldnp"
        minSdk = 29
        targetSdk = 36 // Google Play: obligatorio desde 31/08/2026. Solo metadata Android.
        versionCode = 7
        versionName = "1.0.6"
        vectorDrawables { useSupportLibrary = true }
        resValue("string", "default_web_client_id", firebaseWebClientId3250)
    }

    buildTypes {
        release {
            // R8 experimental: no incorporar a testerv2 ni al lanzamiento sin
            // compilar RELEASE, instalar el binario y repetir el recorrido completo.
            isMinifyEnabled = true
            isShrinkResources = true
            // Datos para diagnosticar crashes en bibliotecas nativas, si estan disponibles.
            ndk.debugSymbolLevel = "SYMBOL_TABLE"
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            // Instalable junto a la version firmada por Google Play.
            // No reemplaza ni elimina datos de Precal DNP testers.
            applicationIdSuffix = ".uitest"
            versionNameSuffix = "-UI"
            isDebuggable = true
            isPseudoLocalesEnabled = true
        }
        create("r8Qa") {
            // Binario RELEASE optimizado, firmado exclusivamente con la
            // clave DEBUG local y con identificador distinto al publicado.
            // Permite comprobar optica + Firebase sin pisar Play.
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            applicationIdSuffix = ".uitest"
            versionNameSuffix = "-R8-QA"
            isDebuggable = false
            matchingFallbacks += listOf("release", "debug")
        }
    }

    // La variante QA usa el mismo registro Firebase que la app debug
    // com.dg.precaldnp.uitest, nunca las credenciales publicas release.
    sourceSets {
        getByName("r8Qa") {
            res.srcDir("src/debug/res")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        viewBinding = true
        resValues = true
    }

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


// Robolectric 4.13 requires instrumented SDKs for API 29, 33 and 34.
// IMPORTANT: each version must be resolved using its OWN Gradle configuration.
// A single configuration resolves the same module to only one selected version,
// leaving the other Robolectric SDK jars missing even when dependencies are listed.
val robolectricSdkVersions3250 = listOf(
    "10-robolectric-5803371-i6", // API 29
    "13-robolectric-9030017-i6", // API 33 - ParcelableCircuit3250Test
    "14-robolectric-10818077-i6" // API 34 - unpinned Robolectric tests
)
val robolectricSdkConfigurations3250 = robolectricSdkVersions3250.mapIndexed { index3250, version3250 ->
    configurations.create("robolectricSdkJar${index3250}3250") {
        isCanBeConsumed = false
        isCanBeResolved = true
        isTransitive = false
    }.also { configuration3250 ->
        dependencies.add(
            configuration3250.name,
            "org.robolectric:android-all-instrumented:$version3250"
        )
    }
}
// Sync removes any stale i4 artifacts, but only inside this dedicated build
// output. Do not modify Gradle's shared cache or the production application.
val prefetchRobolectricSdkJars3250 by tasks.registering(Sync::class) {
    from(robolectricSdkConfigurations3250)
    into(layout.buildDirectory.dir("robolectric-sdk-jars-3250"))
}
tasks.withType<Test>().configureEach {
    dependsOn(prefetchRobolectricSdkJars3250)
    systemProperty(
        "robolectric.dependency.dir",
        layout.buildDirectory.dir("robolectric-sdk-jars-3250").get().asFile.absolutePath
    )
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.13")
    implementation("com.android.billingclient:billing-ktx:9.1.0")
    implementation(platform("com.google.firebase:firebase-bom:35.1.0"))
    implementation("com.google.firebase:firebase-analytics")
    implementation("com.google.firebase:firebase-auth")
    implementation("com.google.firebase:firebase-firestore")
    implementation("androidx.credentials:credentials:1.5.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
    // ⚠️ Importante: NO mezcles "libs.androidx.camera.*" con strings con versión distinta.
    // Elegí uno solo (catálogo o hardcode) y que TODAS las camera-* tengan la MISMA versión.

    implementation("androidx.camera:camera-core:1.5.3")
    implementation("androidx.camera:camera-camera2:1.5.3")
    implementation("androidx.camera:camera-lifecycle:1.5.3")
    implementation("androidx.camera:camera-view:1.5.3")
    implementation("androidx.camera:camera-video:1.5.3")
    implementation("androidx.camera:camera-extensions:1.5.3")

    implementation(libs.androidx.constraintlayout)
    implementation("org.opencv:opencv:4.13.0")
    implementation("com.google.ai.edge.litert:litert:1.4.2")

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
    // Video3D uses Android Graphics + OpenCV, not Jetpack Compose.
    // Remove unused Compose dependencies: ui 1.13.0 requires compileSdk 37 / AGP 9.1,
    // whereas this frozen V5-derived experiment intentionally targets SDK 36.
}

/* Experimental model is fetched ONCE at build time, never during capture.
 * Digest checked before publishing; model is not committed to Git. */
abstract class FetchDemolensModel3250 : DefaultTask() {
    @get:OutputDirectory
    abstract val outputDirectory: DirectoryProperty

    @TaskAction
    fun fetch() {
        val modelName = "Depth-Anything-V2-Metric-Hypersim-Small-fp32.tflite"
        val file = outputDirectory.file(modelName).get().asFile
        val expected = "c886c9a1ccd7743c8a15a6090b199ab85d33877e19bcc261f1ebf4503f1752e3"
        fun digest(f: File): String {
            val md = MessageDigest.getInstance("SHA-256")
            f.inputStream().buffered().use { input ->
                val buffer = ByteArray(65536)
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    md.update(buffer, 0, n)
                }
            }
            return md.digest().joinToString("") { "%02x".format(it.toInt() and 255) }
        }
        if (!file.isFile || digest(file) != expected) {
            file.parentFile.mkdirs()
            val tmp = File(file.parentFile, file.name + ".part")
            try {
                val connection = URI("https://huggingface.co/litert-community/Depth-Anything-V2-Metric-Hypersim-Small/resolve/main/" + modelName).toURL().openConnection()
                connection.connectTimeout = 30000
                connection.readTimeout = 60000
                connection.getInputStream().use { input -> tmp.outputStream().use { input.copyTo(it) } }
                check(digest(tmp) == expected) { "Demolens model SHA256 mismatch" }
                Files.move(tmp.toPath(), file.toPath(), StandardCopyOption.REPLACE_EXISTING)
            } finally { tmp.delete() }
        }
    }
}
val fetchDemolensModel3250 = tasks.register<FetchDemolensModel3250>("fetchDemolensModel3250") {
    outputDirectory.set(layout.buildDirectory.dir("generated/demolensDepthAssets3250"))
}
androidComponents {
    // Keep both UI builds at code 6 so testers can switch branches without a downgrade.
    listOf("debug", "r8Qa").forEach { uiType ->
        onVariants(selector().withBuildType(uiType)) { variant ->
            variant.outputs.forEach { output -> output.versionCode.set(6) }
        }
    }

    onVariants(selector().all()) { variant ->
        variant.sources.assets?.addGeneratedSourceDirectory(fetchDemolensModel3250, FetchDemolensModel3250::outputDirectory)
    }
}
android.androidResources.noCompress += "tflite"
