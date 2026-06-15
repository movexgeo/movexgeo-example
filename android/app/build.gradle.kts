plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "movex.geo.example"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.movexgeo.example"
        minSdk = 24
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"

        // Override at build time:
        //   ./gradlew :app:assembleDebug \
        //     -PmovexGeoKey=pub_live_yourkey \
        //     -PmovexGeoEndpoint=production
        //
        // Defaults target the local fast-track dev stack run by the
        // movex-geo repo's `make dev-up` (emulator host loopback at
        // 10.0.2.2 → host's localhost).
        buildConfigField(
            "String",
            "MOVEX_GEO_KEY",
            "\"${project.findProperty("movexGeoKey") ?: "pub_live_devkey_paid"}\"",
        )
        // MOVEX_GEO_ENDPOINT picks which Endpoints preset MainActivity uses:
        //   "localDev"   - default; http://10.0.2.2:8090 etc. (emulator host loopback)
        //   "production" - https://movex.citymall.live (single-host path-routed)
        buildConfigField(
            "String",
            "MOVEX_GEO_ENDPOINT",
            "\"${project.findProperty("movexGeoEndpoint") ?: "localDev"}\"",
        )
    }

    buildFeatures {
        compose = true
        buildConfig = true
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
    // movex.geo SDK — published Maven Central artefact.
    // See https://central.sonatype.com/artifact/com.movexgeo/sdk
    implementation("com.movexgeo:sdk:2.0.0")

    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.10.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
    debugImplementation("androidx.compose.ui:ui-tooling")
}
