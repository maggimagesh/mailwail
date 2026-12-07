plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// Release signing comes from CI secrets. Without them the release build is
// signed with the debug key, which is fine for local testing only.
val keystoreFile = System.getenv("MAILWAIL_KEYSTORE_FILE")

android {
    namespace = "app.mailwail"
    compileSdk = 35

    defaultConfig {
        applicationId = "app.mailwail"
        minSdk = 26
        targetSdk = 35
        // CI sets these with tools/version.py: every push raises the patch number,
        // [minor] or [major] in a commit message raises the others.
        versionCode = System.getenv("VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("VERSION_NAME") ?: "0.0.0-local"
        // Emulator tests (app/src/androidTest), run by tools/emulator/run_tests.sh.
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreFile != null) {
            create("release") {
                storeFile = file(keystoreFile)
                storePassword = System.getenv("MAILWAIL_KEYSTORE_PASSWORD")
                // Only the keystore and its password are needed: the key is called "mailwail"
                // and shares the keystore's password unless these say otherwise.
                keyAlias = System.getenv("MAILWAIL_KEY_ALIAS")?.takeIf { it.isNotBlank() } ?: "mailwail"
                keyPassword = System.getenv("MAILWAIL_KEY_PASSWORD")?.takeIf { it.isNotBlank() }
                    ?: System.getenv("MAILWAIL_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = if (keystoreFile != null) signingConfigs.getByName("release") else signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = false
    }

    packaging {
        resources.excludes += setOf("META-INF/*.version", "META-INF/**/LICENSE*", "DebugProbesKt.bin", "kotlin-tooling-metadata.json")
    }

    // Keep Google's dependency metadata block out of the APK: it is only read by Play.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        abortOnError = true
        checkReleaseBuilds = true
        checkDependencies = true
        htmlReport = true
        xmlReport = true
        sarifReport = true
        // Security checks are errors, never warnings.
        error += setOf(
            "AllowBackup", "ExportedContentProvider", "ExportedReceiver", "ExportedService",
            "ExportedPreferenceActivity", "HardcodedDebugMode", "SetJavaScriptEnabled", "AddJavascriptInterface",
            "TrustAllX509TrustManager", "BadHostnameVerifier", "SSLCertificateSocketFactoryGetInsecure",
            "WorldReadableFiles", "WorldWriteableFiles", "GetInstance", "SecureRandom", "PackageManagerGetSignatures",
            "UnsafeImplicitIntentLaunch", "UnspecifiedImmutableFlag", "MutableImplicitPendingIntent",
            "UnsafeIntentLaunch", "UnspecifiedRegisterReceiverFlag", "UseCheckPermission", "UnprotectedSMSBroadcastReceiver",
            "InsecureBaseConfiguration", "UnsafeDynamicallyLoadedCode",
            "SQLiteString", "CommitPrefEdits", "WrongConstant", "InlinedApi", "NewApi", "MissingPermission",
            "ForegroundServiceType",
        )
        disable += setOf("GradleDependency", "NewerVersionAvailable", "AndroidGradlePluginVersion", "OldTargetApi", "ObsoleteSdkInt")
    }

    testOptions {
        unitTests.isIncludeAndroidResources = true
        unitTests.isReturnDefaultValues = false
    }
}

// AndroidX's profile installer adds an exported receiver. MailWail keeps only its
// launcher screen exported, so the library is left out (it only speeds up first start).
configurations.configureEach {
    exclude(group = "androidx.profileinstaller", module = "profileinstaller")
}

dependencies {
    implementation("app.mailwail:core:1.0")

    val composeBom = platform("androidx.compose:compose-bom:2024.12.01")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.9.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.14.1")
    testImplementation("androidx.test:core:1.6.1")
    testImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.0.21")

    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core:1.6.1")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test.uiautomator:uiautomator:2.3.0")
    androidTestImplementation("org.jetbrains.kotlin:kotlin-test-junit:2.0.21")
}

// Robolectric normally downloads Android's framework jar itself while the tests
// run, and that download can fail on CI. Gradle fetches it here instead (with
// its own retries and cache), and the tests run offline from that copy.
val robolectricAndroid: Configuration by configurations.creating { isTransitive = false }
dependencies {
    robolectricAndroid("org.robolectric:android-all-instrumented:15-robolectric-12650502-i7") // Android 15, the target SDK
}
val robolectricJarDir = layout.buildDirectory.dir("robolectric-jars")
val copyRobolectricJars by tasks.registering(Copy::class) {
    from(robolectricAndroid)
    into(robolectricJarDir)
}
tasks.withType<Test>().configureEach {
    dependsOn(copyRobolectricJars)
    systemProperty("robolectric.offline", "true")
    systemProperty("robolectric.dependency.dir", robolectricJarDir.get().asFile.absolutePath)
    testLogging { exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL }
}
