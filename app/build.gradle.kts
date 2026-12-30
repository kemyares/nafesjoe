plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.kemyares.nafis"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kemyares.nafis"
        minSdk = 24
        targetSdk = 35

        val buildCode = project.findProperty("versionCode")?.toString()?.toIntOrNull() ?: 1
        versionCode = buildCode
        versionName = "1.$buildCode"
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        debug {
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

    // الشبكة وقراءة صفحات النفيس (OkHttp + Jsoup)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("org.jsoup:jsoup:1.18.1")

    // السحب للتحديث + الـ QR Code في MainActivity.kt
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")
    implementation("com.google.zxing:core:3.5.3")

    // الخلفية (WorkManager)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // الكوروتينز
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")

    // التعرف على النص داخل التطبيق (In-App OCR)
    implementation("com.google.mlkit:text-recognition:16.0.1")

    // اختبارات الوحدة (Unit Tests)
    testImplementation("junit:junit:4.13.2")
}
