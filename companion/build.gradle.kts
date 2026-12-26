plugins { id("com.android.application") }

kotlin { jvmToolchain(17) }

android {
    namespace = "com.appndroid.companion"
    compileSdk = 37
    defaultConfig {
        applicationId = "com.appndroid.companion"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }
    signingConfigs {
        getByName("debug") {
            storeFile = rootProject.file("test.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }
    buildTypes { release { signingConfig = signingConfigs.getByName("debug") } }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}
