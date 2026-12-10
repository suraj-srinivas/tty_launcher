plugins {
    id("com.android.application")
}

android {
    namespace = "dev.ssrinivas.minimal_home"
    compileSdk = 36

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "dev.ssrinivas.minimal_home"
        minSdk = 30
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            // Intentionally unsigned: F-Droid signs its own builds. Local
            // testers should use :app:assembleDebug (signed with the debug key).
        }
    }

    packaging {
        resources.excludes += setOf("META-INF/*.kotlin_module")
    }
}

// AGP 9 compiles Kotlin through its built-in Kotlin support; there is no
// separate kotlin-android plugin to apply.
