import com.google.gms.googleservices.GoogleServicesPlugin.MissingGoogleServicesStrategy
import java.util.Properties
import java.io.FileInputStream
import java.io.File

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.kotlin.compose)
  alias(libs.plugins.google.devtools.ksp)
  alias(libs.plugins.google.services)
}

android {
  namespace = "com.example"
  compileSdk { version = release(36) { minorApiLevel = 1 } }

  defaultConfig {
    applicationId = "com.simple.cineflix"
    minSdk = 24
    targetSdk = 36
    versionCode = 2026122205
    versionName = "2026.12.22.05"
    // Opt-in integration only. Do not enable until the matching backend is deployed and tested.
    buildConfigField("boolean", "CINEFLIX_DEVICE_LIMITS", (providers.gradleProperty("cineflixDeviceLimits").orNull == "true").toString())
  }

  val keystorePropertiesFile = rootProject.file("key.properties")
  val keystoreProperties = Properties()
  if (keystorePropertiesFile.exists()) {
    keystoreProperties.load(FileInputStream(keystorePropertiesFile))
  }

  signingConfigs {
    create("release") {
      val ciKeyPath = System.getenv("CINEFLIX_KEYSTORE_PATH")?.takeIf { it.isNotBlank() }
      val keyStorePath = ciKeyPath ?: keystoreProperties.getProperty("storeFile") ?: "release-key.jks"
      val resolvedFile = File(keyStorePath)
      storeFile = if (resolvedFile.isAbsolute) resolvedFile else file(keyStorePath)
      storePassword = System.getenv("CINEFLIX_KEYSTORE_PASSWORD") ?: keystoreProperties.getProperty("storePassword")
      keyAlias = System.getenv("CINEFLIX_KEY_ALIAS") ?: keystoreProperties.getProperty("keyAlias")
      keyPassword = System.getenv("CINEFLIX_KEY_PASSWORD") ?: keystoreProperties.getProperty("keyPassword")
      if (ciKeyPath != null || keyStorePath.endsWith(".p12", ignoreCase = true)) {
        storeType = "PKCS12"
      }
    }
    create("debugConfig") {
      storeFile = file("${rootDir}/debug.keystore")
      storePassword = "android"
      keyAlias = "androiddebugkey"
      keyPassword = "android"
    }
  }

  buildTypes {
    release {
      isCrunchPngs = true
      isMinifyEnabled = true
      isShrinkResources = true
      proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
      signingConfig = signingConfigs.getByName("release")
    }
    debug {
      buildConfigField("boolean", "CINEFLIX_UI_FIXTURES", (providers.gradleProperty("cineflixUiFixtures").orNull == "true").toString())
    }
  }
  lint {
    checkReleaseBuilds = false
    abortOnError = false
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_11
    targetCompatibility = JavaVersion.VERSION_11
  }
  buildFeatures {
    compose = true
    buildConfig = true
  }
}



googleServices {
  missingGoogleServicesStrategy = MissingGoogleServicesStrategy.WARN
}


// Some unused dependencies are commented out below instead of being removed.
// This makes it easy to add them back in the future if needed.
dependencies {
  implementation(platform(libs.androidx.compose.bom))
  implementation(platform(libs.firebase.bom))
  // implementation(libs.accompanist.permissions)
  implementation(libs.androidx.activity.compose)
  implementation("androidx.appcompat:appcompat:1.6.1")
  // implementation(libs.androidx.camera.camera2)
  // implementation(libs.androidx.camera.core)
  // implementation(libs.androidx.camera.lifecycle)
  // implementation(libs.androidx.camera.view)
  implementation(libs.androidx.compose.material.icons.core)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.ui.graphics)
  implementation(libs.androidx.compose.ui.tooling.preview)
  implementation(libs.androidx.core.ktx)
  // implementation(libs.androidx.datastore.preferences)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.runtime.ktx)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.navigation.compose)
  implementation(libs.androidx.room.ktx)
  implementation(libs.androidx.room.runtime)
  implementation(libs.coil.compose)
  implementation(libs.coil.svg)
  implementation(libs.converter.moshi)
  implementation("com.google.firebase:firebase-auth")
  implementation("com.google.firebase:firebase-database")
  implementation("androidx.lifecycle:lifecycle-process:2.8.7")
  implementation("androidx.credentials:credentials:1.3.0")
  implementation("androidx.credentials:credentials-play-services-auth:1.3.0")
  implementation("com.google.android.gms:play-services-code-scanner:16.1.0")
  implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
  implementation(libs.firebase.ai)
  implementation(libs.firebase.appcheck.recaptcha)
  implementation(libs.kotlinx.coroutines.android)
  implementation(libs.kotlinx.coroutines.core)
  implementation(libs.logging.interceptor)
  implementation(libs.moshi.kotlin)
  implementation(libs.okhttp)
  implementation("com.squareup.okhttp3:okhttp-dnsoverhttps:4.10.0")
  // implementation(libs.play.services.location)
  implementation(libs.retrofit)
  debugImplementation(libs.androidx.compose.ui.tooling)
  "ksp"(libs.androidx.room.compiler)
  "ksp"(libs.moshi.kotlin.codegen)
  implementation(libs.androidx.media3.exoplayer)
  implementation(libs.androidx.media3.ui)
  implementation(libs.androidx.media3.session)
  implementation(libs.androidx.media3.exoplayer.dash)
  implementation(libs.androidx.media3.exoplayer.hls)
  implementation(libs.androidx.work.runtime.ktx)
  implementation("com.google.android.gms:play-services-cast-framework:21.4.0")
  implementation("androidx.mediarouter:mediarouter:1.7.0")
  testImplementation("junit:junit:4.13.2")
  testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.9.0")
  testImplementation("org.json:json:20240303")
}
