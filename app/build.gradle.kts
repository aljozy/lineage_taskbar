plugins {
    id("com.android.application") version "8.13.2"
}

android {
    namespace = "io.github.lineagetaskbar.enabler"
    compileSdk = 36
    buildToolsVersion = "36.0.0"

    defaultConfig {
        applicationId = "io.github.lineagetaskbar.enabler"
        minSdk = 36
        targetSdk = 36
        versionCode = 10
        versionName = "0.2.1"
    }

    buildFeatures {
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    compileOnly("io.github.libxposed:api:101.0.1")
    implementation("io.github.libxposed:service:101.0.0")
}
