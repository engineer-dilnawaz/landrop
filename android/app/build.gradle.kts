plugins {
    id("com.android.application")
}

// The release signing key comes from the environment (CI secrets). It must never change: Android only
// installs an update signed with the same key, and the app's fixed device id is tied to that key too.
val keystore = System.getenv("ANDROID_KEYSTORE_PATH")

android {
    namespace = "io.github.engineerdilnawaz.landrop"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.engineerdilnawaz.landrop"
        minSdk = 29
        targetSdk = 36
        versionCode = (findProperty("versionCode") as String?)?.toInt() ?: 1
        versionName = (findProperty("versionName") as String?) ?: "0.0.0"
    }

    signingConfigs {
        if (keystore != null) {
            create("release") {
                storeFile = file(keystore)
                storePassword = System.getenv("ANDROID_KEYSTORE_PASSWORD")
                keyAlias = System.getenv("ANDROID_KEY_ALIAS")
                keyPassword = System.getenv("ANDROID_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("release") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.15.0")
    // The background connection to the computer, for notifications while LANDrop is closed.
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
}
