plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("com.google.devtools.ksp")
}

android {
    namespace = "com.sensorscroll.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.sensorscroll.app"
        minSdk = 26
        targetSdk = 35
        versionCode = 14
        versionName = "0.5.4"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        viewBinding = true
    }

    // Kunci rilis TIDAK disimpan di repo. Semua nilai dibaca dari environment variable
    // yang diisi workflow GitHub Actions dari GitHub Secrets (lihat docs/RELEASE_SIGNING.md).
    signingConfigs {
        create("release") {
            val path = System.getenv("KEYSTORE_PATH")
            if (!path.isNullOrBlank()) {
                storeFile = file(path)
                storePassword = System.getenv("KEYSTORE_PASSWORD")
                keyAlias = System.getenv("KEY_ALIAS")
                keyPassword = System.getenv("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            // R8 dimatikan: MediaPipe/Room rawan rusak oleh pemadatan kode, dan pemakaian masih pribadi.
            isMinifyEnabled = false
            isShrinkResources = false
            if (!System.getenv("KEYSTORE_PATH").isNullOrBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    // Lint tidak boleh menggagalkan build APK (tetap dilaporkan sebagai peringatan)
    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }

    // Model MediaPipe sebaiknya tidak dikompres di dalam APK
    androidResources {
        noCompress += listOf("task", "tflite")
    }
}

// Cegah APK rilis "tanpa tanda tangan" lolos diam-diam: gagal jelas bila rahasia belum diisi.
gradle.taskGraph.whenReady {
    val buildsRelease = allTasks.any { it.path == ":app:assembleRelease" || it.path == ":app:bundleRelease" }
    if (buildsRelease) {
        val missing = listOf("KEYSTORE_PATH", "KEYSTORE_PASSWORD", "KEY_ALIAS", "KEY_PASSWORD")
            .filter { System.getenv(it).isNullOrBlank() }
        if (missing.isNotEmpty()) {
            throw GradleException(
                "Build rilis butuh environment variable: ${missing.joinToString()}. " +
                    "Isi GitHub Secrets sesuai docs/RELEASE_SIGNING.md."
            )
        }
    }
}

// Ekspor skema Room ke app/schemas/ supaya riwayat skema tercatat di Git
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.activity:activity-ktx:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-service:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    // Kamera
    val cameraxVersion = "1.4.1"
    implementation("androidx.camera:camera-core:$cameraxVersion")
    implementation("androidx.camera:camera-camera2:$cameraxVersion")
    implementation("androidx.camera:camera-lifecycle:$cameraxVersion")
    implementation("androidx.camera:camera-view:$cameraxVersion")

    // Deteksi tangan (berjalan di perangkat)
    implementation("com.google.mediapipe:tasks-vision:0.10.21")

    // Database lokal
    val roomVersion = "2.6.1"
    implementation("androidx.room:room-runtime:$roomVersion")
    implementation("androidx.room:room-ktx:$roomVersion")
    ksp("androidx.room:room-compiler:$roomVersion")
}
