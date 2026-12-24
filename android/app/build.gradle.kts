import java.util.Properties

plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

val local = Properties().apply {
  rootDir.resolve("local.properties").takeIf { it.exists() }?.inputStream()?.use { load(it) }
}

android {
  namespace = "dev.objectfinder"
  compileSdk = 37

  defaultConfig {
    applicationId = "dev.objectfinder"
    minSdk = 31
    targetSdk = 36
    versionCode = 1
    versionName = "0.1"
    testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    // "0" means Developer Mode. Put real values from the Wearables Developer Center in local.properties.
    manifestPlaceholders["mwdat_application_id"] = local.getProperty("mwdat_application_id", "0")
    manifestPlaceholders["mwdat_client_token"] = local.getProperty("mwdat_client_token", "0")
  }
  compileOptions {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
  }
  // The simulator opens the .mp4 samples by file descriptor, so they must stay uncompressed.
  androidResources { noCompress += "mp4" }
  packaging { resources { excludes += "/META-INF/{AL2.0,LGPL2.1}" } }
}

dependencies {
  implementation(platform(libs.compose.bom))
  implementation(libs.activity.compose)
  implementation(libs.material3)
  implementation(libs.lifecycle.compose)
  implementation(libs.mwdat.core)
  implementation(libs.mwdat.camera)
  implementation(libs.mwdat.mockdevice)
  debugImplementation(libs.ui.test.manifest)
  testImplementation(libs.junit)
  androidTestImplementation(platform(libs.compose.bom))
  androidTestImplementation(libs.ui.test.junit4)
  androidTestImplementation(libs.test.junit)
  androidTestImplementation(libs.test.runner)
}
