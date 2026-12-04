import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kover)
}
// Release signing, same scheme as tenseven-launcher. The key never lives in this repository: either a
// keystore.properties file at the repository root (git-ignored) with storeFile, storePassword, keyAlias and
// keyPassword, or the environment variables TENSEVEN_KEYSTORE, TENSEVEN_KEYSTORE_PASSWORD, TENSEVEN_KEY_ALIAS and
// TENSEVEN_KEY_PASSWORD. With neither, the release build is left unsigned. See README.md.
val keystoreProperties =
    Properties().apply {
        val file = rootProject.file("keystore.properties")
        if (file.isFile) file.inputStream().use { load(it) }
    }

fun signingValue(
    property: String,
    variable: String,
): String? = (keystoreProperties.getProperty(property) ?: System.getenv(variable))?.takeIf { it.isNotBlank() }

val releaseStoreFile = signingValue("storeFile", "TENSEVEN_KEYSTORE")
val releaseStorePassword = signingValue("storePassword", "TENSEVEN_KEYSTORE_PASSWORD")
val releaseKeyAlias = signingValue("keyAlias", "TENSEVEN_KEY_ALIAS")
val releaseKeyPassword = signingValue("keyPassword", "TENSEVEN_KEY_PASSWORD")
val releaseSigned =
    releaseStoreFile != null && releaseStorePassword != null && releaseKeyAlias != null && releaseKeyPassword != null

android {
    namespace = "io.github.aimindseye.tenseven.keyboard"
    compileSdk = 36

    defaultConfig {
        applicationId = "io.github.aimindseye.tenseven.keyboard"
        minSdk = 34
        targetSdk = 36
        // tools/build-release.sh passes -Ptenseven.versionName and -Ptenseven.versionCode for a release.
        versionCode = (project.findProperty("tenseven.versionCode") as String?)?.toInt() ?: 2
        versionName = (project.findProperty("tenseven.versionName") as String?) ?: "0.2.0"
    }

    signingConfigs {
        if (releaseSigned) {
            create("release") {
                storeFile = file(releaseStoreFile!!)
                storePassword = releaseStorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            if (releaseSigned) signingConfig = signingConfigs.getByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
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
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.material3)

    // Required to host ComposeView cleanly inside InputMethodService
    implementation("androidx.lifecycle:lifecycle-viewmodel-ktx:2.8.7")
    implementation("androidx.savedstate:savedstate-ktx:1.2.1")

    testImplementation(libs.junit)
    testImplementation("org.json:json:20240303")
}
