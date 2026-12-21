plugins {
    id("com.android.application") version "9.1.1"
}
android {
    namespace = "com.simple.cineflix.preview"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.simple.cineflix.preview"
        minSdk = 24
        targetSdk = 34
        versionCode = 1
        versionName = "0.1-preview"
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
dependencies {
    implementation("androidx.media3:media3-exoplayer:1.5.1")
    implementation("androidx.media3:media3-ui:1.5.1")
}
