// Tests only, never released: a tiny app that posts notifications shaped like
// Gmail's, so the emulator tests can send MailWail a "mail" without a Google
// account. It uses Gmail's package name because MailWail listens to Gmail only.
plugins {
    id("com.android.application")
}

android {
    namespace = "test.fakegmail"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.google.android.gm"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "test"
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = false
    }

    lint {
        checkReleaseBuilds = false
    }
}
