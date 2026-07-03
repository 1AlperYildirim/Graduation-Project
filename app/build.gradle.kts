// build.gradle.kts (app) - MODÜL SEVİYESİ

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.example.bletest"
    compileSdk = 34 // Daha yeni Compose sürümleri için SDK'yı 34'e yükseltmek daha güvenli.

    defaultConfig {
        applicationId = "com.example.bletest"
        minSdk = 24 // Raporunuzdaki hedef (API 24)
        targetSdk = 34 // Compile SDK ile aynı tutmak en iyi pratik.
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_1_8
        targetCompatibility = JavaVersion.VERSION_1_8
    }
    kotlinOptions {
        jvmTarget = "1.8"
    }

    // Kotlin ve Compose kodunun çalışması için bu ayarlar eklenmeli
    buildFeatures {
        compose = true
        viewBinding = true
    }
    composeOptions {
        kotlinCompilerExtensionVersion = "1.5.8" // Kullanılan Kotlin sürümüne uygun güncel sürüm
    }
}

dependencies {
    implementation("com.google.android.gms:play-services-location:21.3.0")
    // --- Mevcut Bağımlılıklar ---
    implementation("androidx.core:core-ktx:1.9.0")
    implementation("androidx.appcompat:appcompat:1.6.1")
    implementation("com.google.android.material:material:1.9.0")
    // --- Compose UI Bağımlılıkları (XML yerine bunlar kullanılır) ---
    // Compose Temel
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")

    // Compose Material 3 (TopAppBar ve Scaffold'u içerir, hataları çözer)
    implementation("androidx.compose.material3:material3:1.2.1")

    // Compose Activity ve ViewModel Desteği (MainActivity ve ViewModel için kritik)
    implementation("androidx.activity:activity-compose:1.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.7.0")

    // Coroutine Desteği (ViewModelScope ve Flow için)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.7.3")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.7.3")

    // --- Test Bağımlılıkları ---
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.1.5")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.5.1")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")

    implementation("androidx.compose.material:material-icons-extended")
}