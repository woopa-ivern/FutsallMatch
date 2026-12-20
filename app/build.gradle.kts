plugins {
    // AGP versi terbaru sudah mendukung Kotlin secara bawaan, jadi cukup plugin ini saja
    id("com.android.application")
}

android {
    namespace = "com.futsalmatch.app"
    compileSdk = 34

    defaultConfig {
        applicationId = "com.futsalmatch.app"
        minSdk = 24
        targetSdk = 34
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

    // Menentukan kompatibilitas Java 17 (target Kotlin otomatis mengikuti JDK 17)
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Mengaktifkan ViewBinding agar bisa mengakses ID XML secara aman tanpa findViewById
    buildFeatures {
        viewBinding = true
    }
}

dependencies {
    // Library inti AndroidX dan Material Design 3
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("com.google.android.material:material:1.12.0")
    implementation("androidx.constraintlayout:constraintlayout:2.1.4")
    implementation("androidx.recyclerview:recyclerview:1.3.2")
    implementation("androidx.cardview:cardview:1.0.0")
    implementation("androidx.fragment:fragment-ktx:1.8.2")
    implementation("androidx.activity:activity-ktx:1.9.1")

    // Pull-to-Refresh untuk menyegarkan data dari Supabase secara manual
    implementation("androidx.swiperefreshlayout:swiperefreshlayout:1.1.0")

    // Networking ke Supabase PostgREST API (OkHttp + Gson)
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation("com.google.code.gson:gson:2.11.0")

    // Kotlin Coroutines untuk operasi jaringan asynchronous (Dispatchers.IO)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.4")

    // Glide untuk memuat foto tim dari penyimpanan internal
    implementation("com.github.bumptech.glide:glide:4.16.0")

    // Unit & UI Testing bawaan
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.6.1")
}
