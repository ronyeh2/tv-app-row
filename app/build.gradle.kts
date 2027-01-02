plugins { id("com.android.application") }

android {
    namespace = "io.github.ronyeh2.approw"
    compileSdk = 36
    defaultConfig {
        applicationId = "io.github.ronyeh2.approw"
        minSdk = 29
        targetSdk = 36
        versionCode = 6
        versionName = "1.2.3"
    }
    buildFeatures { buildConfig = true }
    buildTypes { release { isMinifyEnabled = false; signingConfig = signingConfigs.getByName("debug") } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
