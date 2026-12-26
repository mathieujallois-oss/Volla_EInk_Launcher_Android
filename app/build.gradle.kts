plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "org.einklauncher.home"
    compileSdk = 34

    defaultConfig {
        applicationId = "org.einklauncher.home"
        minSdk = 26
        targetSdk = 34
        versionCode = 215
        versionName = "10.44.10"
    }

    // Signature stable : sans elle, GitHub Actions genere une nouvelle
    // cle debug a chaque build et Android refuse la mise a jour.
    signingConfigs {
        create("stable") {
            storeFile = file("eink-release.p12")
            storePassword = "einklauncher"
            keyAlias = "eink"
            keyPassword = "einklauncher"
            storeType = "PKCS12"
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.getByName("stable")
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
            signingConfig = signingConfigs.getByName("stable")
            isMinifyEnabled = false
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.viewpager2:viewpager2:1.1.0")
    implementation("androidx.activity:activity-ktx:1.9.2")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
}
