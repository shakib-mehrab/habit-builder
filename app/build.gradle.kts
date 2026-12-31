plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.shakibmehrab.habitbuilder"
    compileSdk { version = release(37) { minorApiLevel = 2 } }
    buildToolsVersion = "37.0.0"

    defaultConfig {
        applicationId = "com.shakibmehrab.habitbuilder"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "0.2.0"
        // Neither value is secret. Empty values hide the backup section.
        buildConfigField("String", "BACKUP_URL", "\"${property("habit.backupUrl")}\"")
        buildConfigField("String", "GOOGLE_CLIENT_ID", "\"${property("habit.googleClientId")}\"")
    }
    buildTypes {
        // -Phabit.suffix=.lab builds a second copy for testing, next to the real one.
        debug { applicationIdSuffix = property("habit.suffix").toString() }
        release {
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
    implementation("androidx.credentials:credentials:1.6.0")
    implementation("androidx.credentials:credentials-play-services-auth:1.6.0")
    implementation("com.google.android.libraries.identity.googleid:googleid:1.2.1")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20250517")
}
