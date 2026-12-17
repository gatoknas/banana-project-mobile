
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android.plugin)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.sqldelight)
}

val localProperties = Properties()
val localPropertiesFile = rootProject.file("local.properties")
if (localPropertiesFile.exists()) {
    localProperties.load(localPropertiesFile.inputStream())
}
val apiBaseUrl = localProperties.getProperty("API_BASE_URL") ?: "\"http://localhost:8082\""
val oidcIssuerUri = localProperties.getProperty("OIDC_ISSUER_URI") ?: "\"https://auth.ayurami.com/application/o/ayurami-mobile-pos/\""
val oidcClientId = localProperties.getProperty("OIDC_CLIENT_ID") ?: "\"ayurami-mobile-pos\""
val oidcRedirectUri = localProperties.getProperty("OIDC_REDIRECT_URI") ?: "\"com.ayurami.pos://auth/callback\""
val oidcScope = localProperties.getProperty("OIDC_SCOPE") ?: "\"openid profile email offline_access\""
val allowLegacyLogin = localProperties.getProperty("ALLOW_LEGACY_LOGIN") ?: "true"

android {
    namespace = "org.banana.project"
    compileSdk = 36

    defaultConfig {
        applicationId = "org.banana.project"
        minSdk = 33
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        manifestPlaceholders["appAuthRedirectScheme"] = "com.ayurami.pos"
        buildConfigField("String", "API_BASE_URL", apiBaseUrl)
        buildConfigField("String", "OIDC_ISSUER_URI", oidcIssuerUri)
        buildConfigField("String", "OIDC_CLIENT_ID", oidcClientId)
        buildConfigField("String", "OIDC_REDIRECT_URI", oidcRedirectUri)
        buildConfigField("String", "OIDC_SCOPE", oidcScope)
        buildConfigField("boolean", "ALLOW_LEGACY_LOGIN", allowLegacyLogin)
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlin {
        compilerOptions {
            jvmTarget.set(JvmTarget.JVM_17)
        }
    }
}

// SQLDelight configuration
sqldelight {
    databases {
        create("BananaDatabase") {
            packageName.set("org.banana.project.data.database")
            schemaOutputDirectory.set(file("src/main/sqldelight/databases"))
        }
    }
}

kotlin {
    jvmToolchain(17)
}


dependencies {

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.material)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.lifecycle.viewmodel)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.runtime)
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.10.0")
    implementation(libs.hilt.android)
    implementation(libs.androidx.compose.material3.window.size.class1)
    ksp(libs.hilt.compiler)

    // Add this line for hiltViewModel()
    implementation("androidx.hilt:hilt-navigation-compose:1.3.0")

    // Compose
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    debugImplementation(libs.androidx.compose.ui.tooling)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.material.icons.extended)

    // Coroutines for async operations
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")

    // Kotlinx Serialization
    implementation(libs.kotlinx.serialization.json)

    // Voyager Navigation
    implementation(libs.voyager.navigator)

    // SQLDelight database
    implementation(libs.sqldelight.android.driver)
    implementation(libs.sqldelight.coroutines.extensions)

    testImplementation(libs.junit)
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)

    // Networking
    implementation(libs.retrofit)
    implementation(libs.retrofit.kotlinx.serialization)
    implementation(libs.okhttp)
    implementation(libs.okhttp.logging)

    // Security & OIDC PKCE (Authentik)
    implementation(libs.androidx.security.crypto)
    implementation(libs.appauth)

    // Coil for image loading (avatar)
    implementation(libs.coil.compose)
}

// Automatically forward host API port 8082 to USB-connected Android devices via ADB reverse
tasks.register("reverseAdbPorts") {
    group = "development"
    description = "Forward host API port 8082 to connected Android devices via ADB reverse"
    doLast {
        try {
            val sdkDir = localProperties.getProperty("sdk.dir")
                ?.replace("\\:", ":")
                ?.replace("\\\\", "/")
            val adbExe = if (sdkDir != null) {
                val file = file("$sdkDir/platform-tools/adb.exe")
                if (file.exists()) file.absolutePath else "adb"
            } else "adb"

            ProcessBuilder(adbExe, "reverse", "tcp:8082", "tcp:8082")
                .redirectErrorStream(true)
                .start()
                .waitFor()
        } catch (_: Exception) {
            // Silently ignore if device is not connected or adb is unavailable
        }
    }
}

if (System.getenv("CI") == null) {
    tasks.matching {
        it.name.startsWith("install") ||
        it.name.startsWith("assemble") ||
        it.name == "preBuild"
    }.configureEach {
        dependsOn("reverseAdbPorts")
    }
}

