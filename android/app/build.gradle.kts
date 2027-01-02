plugins { id("com.android.application"); id("org.jetbrains.kotlin.plugin.compose") }

android {
    namespace = "id.zevo.cinvo"
    compileSdk { version = release(37) { minorApiLevel = 1 } }
    defaultConfig {
        applicationId = "id.zevo.cinvo"
        minSdk = 24
        targetSdk = 37
        versionCode = 12
        versionName = "0.3.10"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        val ratingClientId = System.getenv("CINVO_RATING_WEB_CLIENT_ID") ?: ""
        require(ratingClientId.isEmpty() || ratingClientId.matches(Regex("[0-9]+-[a-z0-9-]+\\.apps\\.googleusercontent\\.com"))) { "Invalid Google Web client ID" }
        buildConfigField("String", "RATING_GOOGLE_WEB_CLIENT_ID", "\"$ratingClientId\"")
    }
    // Credentials are supplied only by the release build environment, never by source control.
    val releaseKeystorePath = System.getenv("CINVO_RELEASE_KEYSTORE")
    if (!releaseKeystorePath.isNullOrBlank()) {
        val releaseSigning = signingConfigs.create("cinvoRelease") {
            storeFile = file(releaseKeystorePath)
            storePassword = System.getenv("CINVO_RELEASE_STORE_PASSWORD") ?: error("Missing release keystore password")
            keyAlias = System.getenv("CINVO_RELEASE_KEY_ALIAS") ?: error("Missing release key alias")
            keyPassword = System.getenv("CINVO_RELEASE_KEY_PASSWORD") ?: error("Missing release key password")
        }
        buildTypes.getByName("release").signingConfig = releaseSigning
    }
    buildFeatures { compose = true; buildConfig = true }
    splits {
        abi {
            isEnable = true
            reset()
            include("arm64-v8a", "armeabi-v7a", "x86", "x86_64")
            isUniversalApk = true
        }
    }
    externalNativeBuild { cmake { path = file("src/main/cpp/CMakeLists.txt"); version = "3.22.1" } }

    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { compilerOptions { jvmTarget = org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17 } }
dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.12.00")
    implementation(composeBom)
    androidTestImplementation(composeBom)
    implementation("androidx.activity:activity-compose:1.13.0")
    implementation("androidx.security:security-crypto:1.1.0")
    implementation("com.google.zxing:core:3.5.3")
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.11.0")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-play-services:1.11.0")
    implementation("com.google.mlkit:translate:17.0.3")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition:19.0.2")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-chinese:16.0.2")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-japanese:16.0.2")
    implementation("com.google.android.gms:play-services-mlkit-text-recognition-korean:16.0.2")
    implementation("com.alphacephei:vosk-android:0.3.47")
    implementation("androidx.work:work-runtime-ktx:2.10.1")
    implementation("androidx.webkit:webkit:1.16.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-exoplayer-hls:1.11.1")
    implementation("androidx.media3:media3-ui:1.11.1")
    implementation("io.coil-kt:coil-compose:2.7.0")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
