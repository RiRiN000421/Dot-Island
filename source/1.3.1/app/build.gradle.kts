plugins {
 id("com.android.application")
 id("org.jetbrains.kotlin.android")
 id("org.jetbrains.kotlin.plugin.compose")
}
android {
 namespace = "com.example.nothingisland"
 compileSdk = 35
 defaultConfig {
  applicationId = "io.github.ririn000421.dotisland"
  minSdk = 26
  targetSdk = 35
  versionCode = 131
  versionName = "1.3.1"
 }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
 buildTypes.getByName("debug") { isDebuggable = false }
 buildFeatures { compose = true; buildConfig = true }
}
dependencies {
 implementation("androidx.media3:media3-session:1.5.1")
 implementation(platform("androidx.compose:compose-bom:2024.10.01"))
 implementation("androidx.activity:activity-compose:1.9.3")
 implementation("androidx.compose.material3:material3")
 implementation("androidx.compose.ui:ui")
}
