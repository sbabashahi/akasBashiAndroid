import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
}

val secretsFile = rootProject.file("secrets.properties")
val akasBashiToken: String = Properties().run {
    if (!secretsFile.exists()) {
        throw GradleException("Missing secrets.properties with akasBashiToken=<value>. See README.")
    }
    secretsFile.inputStream().use { load(it) }
    getProperty("akasBashiToken")?.takeIf { it.isNotBlank() }
        ?: throw GradleException("secrets.properties has no akasBashiToken value.")
}

android {
    namespace = "com.saeed.akasbashi"
    compileSdk {
        version = release(37) { minorApiLevel = 2 }
    }

    defaultConfig {
        applicationId = "com.saeed.akasbashi"
        minSdk = 34
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0-stub"
        buildConfigField("String", "AKAS_BASHI_TOKEN", "\"$akasBashiToken\"")
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf("META-INF/INDEX.LIST", "META-INF/io.netty.versions.properties")
        }
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.material3)
    implementation(libs.ktor.server.core)
    implementation(libs.ktor.server.cio)

    testImplementation(libs.junit)
    testImplementation(libs.ktor.server.test.host)
}
