plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
}

android {
    namespace = "com.bidinfluence.omsdk"
    compileSdk = 36

    defaultConfig {
        minSdk = 24
        consumerProguardFiles("consumer-rules.pro")
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    kotlinOptions {
        jvmTarget = "11"
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    // Video quartile bridge only. compileOnly so a banner-only publisher is not forced to ship Media3.
    // TODO(v1.3): move this to a bidinfluence-omsdk-media3 artifact if the display plugin must stay Media3-free.
    compileOnly("androidx.media3:media3-exoplayer:1.4.1")
}
