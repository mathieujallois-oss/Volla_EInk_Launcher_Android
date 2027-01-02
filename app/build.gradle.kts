plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.amiigo.harmattan"
    compileSdk = 34

    defaultConfig {
        applicationId = "org.einklauncher.home"
        minSdk = 26
        targetSdk = 34
        versionCode = 320
        versionName = "1.0.75-beta"
    }

    signingConfigs {
        // MeeGo stable key: this AmiiGo-based build installs over Meego Update without uninstalling.
        create("stable") {
            storeFile = file("eink-release.p12")
            storePassword = "einklauncher"
            keyAlias = "eink"
            keyPassword = "einklauncher"
        }
    }
    buildTypes {
        // The N9 theme PNGs are used as-is from the firmware; don't let aapt re-encode them.
        debug {
            isCrunchPngs = false
            signingConfig = signingConfigs.getByName("stable")
        }
        release {
            isMinifyEnabled = false
            isCrunchPngs = false
            signingConfig = signingConfigs.getByName("stable")
        }
    }
    // IA locale : llama.cpp compilé par le workflow (récupéré dans
    // app/src/main/cpp/llama.cpp avant le build), arm64 uniquement.
    ndkVersion = "27.0.12077973"
    defaultConfig {
        ndk { abiFilters += "arm64-v8a" }
    }
    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }
    defaultConfig {
        externalNativeBuild {
            cmake {
                // libc++_shared.so dans l'APK, sinon libmeego_llm.so ne se charge pas.
                arguments += "-DANDROID_STL=c++_shared"
            }
        }
    }
    packaging {
        jniLibs {
            // Les variantes CPU ggml se chargent par chemin depuis le dossier
            // des bibliothèques natives : elles doivent être extraites.
            useLegacyPackaging = true
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    // CHANGELOG.md from the repo root, for the About page's release notes.
    sourceSets.getByName("main").assets.srcDir(layout.buildDirectory.dir("generated/changelog"))
}

val copyChangelog by tasks.registering(Copy::class) {
    from(rootProject.file("CHANGELOG.md"))
    into(layout.buildDirectory.dir("generated/changelog"))
}
tasks.named("preBuild") { dependsOn(copyChangelog) }

dependencies {
    // UI is plain framework views (full control over drawing and timing). These two are only for the
    // optional Shizuku mode that mirrors the system's recent apps list.
    implementation("dev.rikka.shizuku:api:13.1.5")
    implementation("dev.rikka.shizuku:provider:13.1.5")
    implementation("org.lsposed.hiddenapibypass:hiddenapibypass:4.3")
    // OCR hors ligne des captures jointes à l'IA locale (modèle embarqué).
    implementation("com.google.mlkit:text-recognition:16.0.1")
}
