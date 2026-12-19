plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt)
}

val releaseSigningEnv = listOf(
    "NETRA_KEYSTORE_PATH",
    "NETRA_KEYSTORE_PASSWORD",
    "NETRA_KEY_ALIAS",
    "NETRA_KEY_PASSWORD",
).associateWith { System.getenv(it)?.takeIf(String::isNotBlank) }
val releaseSigningConfigured = releaseSigningEnv.values.all { it != null }
val releaseTaskRequested = gradle.startParameter.taskNames.any {
    it.contains("Release", ignoreCase = true)
}
val signingErrorMessage =
    "Release builds require NETRA_KEYSTORE_PATH, NETRA_KEYSTORE_PASSWORD, " +
        "NETRA_KEY_ALIAS, and NETRA_KEY_PASSWORD to produce a signed APK."

if (releaseTaskRequested && !releaseSigningConfigured) {
    throw GradleException(signingErrorMessage)
}
if (releaseSigningConfigured && !file(releaseSigningEnv.getValue("NETRA_KEYSTORE_PATH")!!).isFile) {
    throw GradleException("NETRA_KEYSTORE_PATH does not point to a readable keystore file.")
}

android {
    namespace = "com.netra.vpn"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.netra.vpn"
        minSdk = 26
        targetSdk = 35
        versionCode = System.getenv("NETRA_VERSION_CODE")?.toIntOrNull() ?: 1
        versionName = System.getenv("NETRA_VERSION_NAME")?.takeIf { it.isNotBlank() } ?: "0.1.0"
    }

    signingConfigs {
        if (releaseSigningConfigured) {
            create("release") {
                storeFile = file(releaseSigningEnv.getValue("NETRA_KEYSTORE_PATH")!!)
                storePassword = releaseSigningEnv.getValue("NETRA_KEYSTORE_PASSWORD")
                keyAlias = releaseSigningEnv.getValue("NETRA_KEY_ALIAS")
                keyPassword = releaseSigningEnv.getValue("NETRA_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            if (releaseSigningConfigured) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }

    packaging {
        resources.excludes += "/META-INF/{AL2.0,LGPL2.1}"
    }
}

dependencies {
    implementation(project(":core:common"))
    implementation(project(":core:designsystem"))
    implementation(project(":core:ui"))
    implementation(project(":core:security"))
    implementation(project(":core:datastore"))
    implementation(project(":core:network"))
    implementation(project(":domain"))
    implementation(project(":data"))
    implementation(project(":vpn:api"))
    implementation(project(":vpn:core"))
    implementation(project(":vpn:protocol-l2tp"))
    implementation(project(":vpn:protocol-ikev2"))
    implementation(project(":feature:splash"))
    implementation(project(":feature:dashboard"))
    implementation(project(":feature:servers"))
    implementation(project(":feature:protocols"))
    implementation(project(":feature:account"))
    implementation(project(":feature:settings"))
    implementation(project(":feature:diagnostics"))

    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.6")
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.navigation.compose)
    implementation(libs.hilt.navigation.compose)

    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.ui.graphics)
    implementation(libs.compose.foundation)
    implementation(libs.compose.material3)
    implementation(libs.compose.material.icons.core)
    implementation(libs.compose.ui.tooling.preview)

    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    debugImplementation(libs.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.truth)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.turbine)
}

tasks.configureEach {
    val packagesRelease = name == "assembleRelease" ||
        name.startsWith("packageRelease") ||
        name.startsWith("bundleRelease")
    if (packagesRelease && !releaseSigningConfigured) {
        doFirst {
            throw GradleException(signingErrorMessage)
        }
    }
}
