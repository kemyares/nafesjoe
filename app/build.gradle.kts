plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.kemyares.nafis"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.kemyares.nafis"
        minSdk = 24
        targetSdk = 34

        // يقرأ رقم الإصدار تلقائيًا من GitHub Actions (-PversionCode)
        val buildCode = project.findProperty("versionCode")?.toString()?.toIntOrNull() ?: 1
        versionCode = buildCode
        versionName = "1.$buildCode"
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

    // لتشغيل الفحص التلقائي في الخلفية (ExamCheckWorker)
    implementation("androidx.work:work-runtime-ktx:2.9.1")

    // لتشغيل الكوروتينز في فحص التحديثات والاتصال بالشبكة
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")
}
