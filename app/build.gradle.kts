plugins {
    alias(libs.plugins.android.application)
}

// ---------------------------------------------------------------------------
// Signing
//
// signing/zbook.p12 is this project's own self-signed release key. It is
// deliberately public and committed: the APKs are sideloaded from GitHub
// Releases, never uploaded to Play, and a key that is only available inside one
// person's laptop would make every CI build un-installable over the previous one
// (Android refuses an update whose signature changed).
//
// If you later want a private key, set these secrets and this file is ignored:
//   ZBOOK_KEYSTORE_BASE64  (base64 of your keystore) -> written to signing/zbook.p12 by CI
//   ZBOOK_KEYSTORE_PASSWORD, ZBOOK_KEY_ALIAS, ZBOOK_KEY_PASSWORD
// ---------------------------------------------------------------------------
val keystoreFile = rootProject.file("signing/zbook.p12")
val hasKeystore = keystoreFile.exists()
// Distinct names on purpose: inside the signingConfigs block, a plain
// `storePassword = storePassword` binds the right-hand side to the property
// being assigned and silently writes null.
val ksStorePassword = System.getenv("ZBOOK_KEYSTORE_PASSWORD") ?: "zbook-release"
val ksAlias = System.getenv("ZBOOK_KEY_ALIAS") ?: "zbook"
val ksKeyPassword = System.getenv("ZBOOK_KEY_PASSWORD") ?: ksStorePassword

// Version metadata comes from CI (tag name / run number) so the installed APK
// always matches the release it was downloaded from.
val vName = (project.findProperty("zbookVersionName") as String?)?.takeIf { it.isNotBlank() } ?: "0.1.0"
val vCode = (project.findProperty("zbookVersionCode") as String?)?.toIntOrNull() ?: 1

android {
    namespace = "com.zahidiubat.zbook"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.zahidiubat.zbook"
        // Android 14 (API 34) is the floor on purpose: it lets the app use the
        // modern WebView, per-app language and foreground-service typing without
        // any legacy branches.
        minSdk = 34
        targetSdk = 36
        versionCode = vCode
        versionName = vName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        create("release") {
            if (hasKeystore) {
                storeFile = keystoreFile
                storePassword = ksStorePassword
                keyAlias = ksAlias
                keyPassword = ksKeyPassword
                // PKCS#12: the format modern keytool writes by default.
                storeType = "PKCS12"
            }
        }
    }

    buildTypes {
        debug {
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            // Always signed: a release build that is not installable is useless,
            // and publishing an unsigned APK is how you get "app not installed".
            if (!hasKeystore) {
                throw GradleException(
                    "signing/zbook.p12 is missing. It is committed on purpose; " +
                        "restore it, or point ZBOOK_KEYSTORE_BASE64 at your own keystore."
                )
            }
            signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "META-INF/LICENSE*",
                "META-INF/NOTICE*",
                "META-INF/*.kotlin_module",
                "DebugProbesKt.bin"
            )
        }
    }

    // Lint used to be switched off in both directions, which made it a decoration.
    // It now fails the build on errors. Warnings stay warnings: this is a 200 KB
    // sideloaded app, not a Play Store submission, and a hardcoded string is not a
    // release blocker.
    lint {
        abortOnError = true
        checkReleaseBuilds = true
        warningsAsErrors = false
        disable += setOf("UnusedResources", "MissingTranslation", "HardcodedText",
                "IconMissingDensityFolder", "UnusedIds")
    }
}

dependencies {
    implementation(libs.androidx.webkit)

    // JVM tests: the polling decision logic, which needs no device.
    testImplementation(libs.junit)

    // Only the smoke test uses these; they are not in the APK. The runner is
    // listed explicitly because ext:junit does not bring it: without it the test
    // APK has no AndroidJUnitRunner and the instrumentation dies on bind.
    // com.google.guava:listenablefuture:1.0 arrives transitively from the test
    // runner. It is an empty stub that exists only to satisfy a POM graph; nothing
    // these three tests touch loads it. It also lives on Maven Central, which
    // answers shared CI runner IPs with HTTP 429, and a dependency that is never
    // used should never be able to fail a build.
    androidTestImplementation(libs.androidx.test.runner) {
        exclude(group = "com.google.guava", module = "listenablefuture")
    }
}

configurations.configureEach {
    exclude(group = "com.google.guava", module = "listenablefuture")
}

// A failing unit test must say which assertion failed and what it saw: the CI job
// only surfaces this task's stdout, and "there were failing tests" is not a bug
// report.
tasks.withType(org.gradle.api.tasks.testing.Test::class.java).configureEach {
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
        showStackTraces = true
    }
}
