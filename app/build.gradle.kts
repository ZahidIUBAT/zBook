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
val storePassword = System.getenv("ZBOOK_KEYSTORE_PASSWORD") ?: "zbook-release"
val alias = System.getenv("ZBOOK_KEY_ALIAS") ?: "zbook"
val keyPassword = System.getenv("ZBOOK_KEY_PASSWORD") ?: storePassword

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
    }

    signingConfigs {
        create("release") {
            if (hasKeystore) {
                storeFile = keystoreFile
                storePassword = storePassword
                this.keyAlias = alias
                this.keyPassword = keyPassword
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

    lint {
        abortOnError = false
        checkReleaseBuilds = false
    }
}

dependencies {
    implementation(libs.androidx.webkit)
}
