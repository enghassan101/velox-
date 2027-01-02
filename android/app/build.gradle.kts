plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// build.sh points these at the signing key
val keyFile = System.getenv("VELOX_KEYSTORE").orEmpty()

android {
    namespace = "com.hassanahmad.velox"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    defaultConfig {
        // The published ID comes first and whole: app stores read it from this line
        applicationId = "com.hassanahmad.velox.preview"
        if (System.getenv("VELOX_KEY_ALIAS") != "velox-preview") applicationId = "com.hassanahmad.velox"
        minSdk = 26
        targetSdk = 37
        versionCode = 50200
        versionName = "5.2.0"
    }
    if (keyFile.isNotEmpty()) signingConfigs.create("velox") {
        storeFile = file(keyFile)
        storePassword = System.getenv("VELOX_STORE_PASS")
        keyAlias = System.getenv("VELOX_KEY_ALIAS")
        keyPassword = System.getenv("VELOX_KEY_PASS")
    }
    buildTypes.getByName("release") {
        isMinifyEnabled = true
        isShrinkResources = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "rules.pro")
        signingConfig = signingConfigs.findByName("velox")
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures.compose = true
    lint {
        checkReleaseBuilds = false // build.sh runs the full check itself
        abortOnError = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.13.1")
    testImplementation("junit:junit:4.13.2")
}
