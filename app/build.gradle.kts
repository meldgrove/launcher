plugins {
    id("com.android.application")
}

android {
    namespace = "io.github.meldgrove.launcher"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "io.github.meldgrove.launcher"
        // GrapheneOS only supports its current Android version.
        minSdk = 37
        targetSdk = 37
        versionCode = 100
        versionName = "0.1.0"
    }

    // Releases are signed with a key outside the repository, passed as
    // environment variables. Without it, the release build stays unsigned.
    val keystore = providers.environmentVariable("LAUNCHER_KEYSTORE").orNull
    if (keystore != null) {
        signingConfigs.create("release") {
            storeFile = file(keystore)
            storePassword = providers.environmentVariable("LAUNCHER_KEYSTORE_PASSWORD").get()
            keyAlias = providers.environmentVariable("LAUNCHER_KEY_ALIAS").get()
            keyPassword = providers.environmentVariable("LAUNCHER_KEYSTORE_PASSWORD").get()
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
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            if (keystore != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // Leaves out the encrypted dependency list for Google Play, which nobody
    // else can read.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    lint {
        warningsAsErrors = true
        // Versions are Dependabot's job.
        disable += setOf("GradleDependency", "AndroidGradlePluginVersion", "NewerVersionAvailable", "OldTargetApi")
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}
