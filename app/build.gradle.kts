import java.util.Properties

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

// The signing key is in keys/, which Git ignores. Without it, release builds are simply not signed.
val signingFile = rootProject.file(property("habit.signing").toString())
val signing = Properties().apply {
    if (signingFile.exists()) signingFile.inputStream().use(::load)
}

android {
    namespace = "com.shakibmehrab.habitbuilder"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.shakibmehrab.habitbuilder"
        minSdk = 26
        targetSdk = 36
        versionCode = property("habit.versionCode").toString().toInt()
        versionName = property("habit.versionName").toString()
        // Not a secret. While it is empty, the backup section stays hidden.
        buildConfigField("String", "BACKUP_URL", "\"${property("habit.backupUrl")}\"")
    }
    signingConfigs {
        if (signing.isNotEmpty()) create("release") {
            storeFile = signingFile.resolveSibling(signing.getProperty("storeFile"))
            storePassword = signing.getProperty("storePassword")
            keyAlias = signing.getProperty("keyAlias")
            keyPassword = signing.getProperty("storePassword")
        }
    }
    buildTypes {
        // -Phabit.suffix=.lab builds a second copy for testing, next to the real one.
        debug {
            applicationIdSuffix = property("habit.suffix").toString()
            buildConfigField("String", "UPDATE_URL", "\"${property("habit.testUpdateUrl")}\"")
        }
        release {
            signingConfig = signingConfigs.findByName("release")
            buildConfigField("String", "UPDATE_URL", "\"${property("habit.updateUrl")}\"")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2026.12.00"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.activity:activity-compose:1.13.1")
    implementation("androidx.core:core-ktx:1.20.0")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
