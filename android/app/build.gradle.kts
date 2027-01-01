import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

// Release signing: keystore.properties (not committed) or environment variables.
val ksProps = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun ks(name: String): String? = ksProps.getProperty(name) ?: System.getenv("GEOVILA_" + name.uppercase())

android {
    namespace = "ro.geovila.lightstudio"
    compileSdk = 36

    defaultConfig {
        applicationId = "ro.geovila.lightstudio"
        minSdk = 26
        targetSdk = 35
        versionCode = 93
        versionName = "7.3"
        ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }          // phones; the engine of the voice model is made for each kind of chip
        // the owner's admin PIN (only its hash) from the local keystore.properties; empty in CI builds
        buildConfigField("String", "DEFAULT_PIN_HASH", "\"" + (ks("adminPinHash") ?: "") + "\"")
    }

    signingConfigs {
        create("release") {
            val store = ks("storeFile")
            if (store != null) {
                storeFile = file(store)
                storePassword = ks("storePassword")
                keyAlias = ks("keyAlias")
                keyPassword = ks("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (ks("storeFile") != null) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures { compose = true; buildConfig = true }
    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
        unitTests.all {
            it.systemProperty("roborazzi.test.record", "true")
            it.systemProperty("robolectric.pixelCopyRenderMode", "hardware")
            it.maxHeapSize = "2g"
        }
    }
    lint { checkReleaseBuilds = false; abortOnError = false }
    androidResources { noCompress += "tflite" }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"; jniLibs.useLegacyPackaging = true }          // packed, the download stays small
}

kotlin {
    compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) }
}

dependencies {
    val bom = platform("androidx.compose:compose-bom:2025.10.01")
    implementation(bom)
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-service:2.9.4")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.9.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
    implementation("com.google.ai.edge.litert:litert:1.4.1")          // runs YAMNet, the model that hears the voice (assets/yamnet.tflite), offline
    implementation("com.google.zxing:core:3.5.3")          // QR codes for the guests' card
    testImplementation("junit:junit:4.13.2")
    // screen rendering tests on the JVM (no device needed)
    testImplementation(bom)
    testImplementation("org.robolectric:robolectric:4.16")
    testImplementation("io.github.takahirom.roborazzi:roborazzi:1.50.0")
    testImplementation("io.github.takahirom.roborazzi:roborazzi-compose:1.50.0")
    testImplementation("androidx.compose.ui:ui-test-junit4")
    testImplementation("androidx.test:core:1.7.0")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
