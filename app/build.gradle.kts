import java.util.Properties
import java.net.URI

val localProperties = Properties().apply {
    load(rootProject.file("local.properties").inputStream())
}

fun requiredLocalProperty(name: String): String = localProperties.getProperty(name)
    ?.trim()
    ?.takeIf { it.isNotEmpty() && it != "null" }
    ?: error("Required local.properties value '$name' is missing or empty.")

val supabaseUrl = requiredLocalProperty("SUPABASE_URL")
val parsedSupabaseUrl = runCatching { URI(supabaseUrl) }.getOrNull()
require(
    parsedSupabaseUrl != null &&
        parsedSupabaseUrl.scheme == "https" &&
        parsedSupabaseUrl.host?.lowercase()?.endsWith(".supabase.co") == true &&
        parsedSupabaseUrl.path in listOf("", "/") &&
        parsedSupabaseUrl.userInfo == null
) { "SUPABASE_URL must be a valid HTTPS Supabase project URL." }

val supabasePublishableKey = requiredLocalProperty("SUPABASE_PUBLISHABLE_KEY")
require(supabasePublishableKey.matches(Regex("sb_publishable_[A-Za-z0-9_-]+"))) {
    "SUPABASE_PUBLISHABLE_KEY must be a non-empty Supabase publishable key."
}

val hayagApiUrl = localProperties.getProperty("HAYAG_API_BASE_URL", "").trim()
val parsedHayagApiUrl = hayagApiUrl.takeIf(String::isNotEmpty)?.let { URI(it) }
require(parsedHayagApiUrl == null || (
    parsedHayagApiUrl.host != null && parsedHayagApiUrl.userInfo == null &&
        parsedHayagApiUrl.query == null && parsedHayagApiUrl.fragment == null &&
        parsedHayagApiUrl.path in listOf("", "/") && (
            parsedHayagApiUrl.scheme == "https" ||
                (parsedHayagApiUrl.scheme == "http" && parsedHayagApiUrl.host in setOf("127.0.0.1", "10.0.2.2"))
        )
)) { "HAYAG_API_BASE_URL must be an HTTPS origin or a local Android debug origin." }

val secureApiUrl = hayagApiUrl.takeIf { parsedHayagApiUrl?.scheme == "https" }.orEmpty()
val releaseStorePath = System.getenv("HAYAG_RELEASE_STORE_FILE")?.trim()?.takeIf(String::isNotEmpty)
    ?: localProperties.getProperty("RELEASE_STORE_FILE", "android/app/release-key.p12").trim()
val releaseStoreFile = rootProject.file(releaseStorePath)
val releaseStorePassword = System.getenv("HAYAG_RELEASE_STORE_PASSWORD")?.trim()
    ?: localProperties.getProperty("RELEASE_STORE_PASSWORD", "").trim()
val releaseKeyPassword = System.getenv("HAYAG_RELEASE_KEY_PASSWORD")?.trim()
    ?: localProperties.getProperty("RELEASE_KEY_PASSWORD", "").trim()
val releaseKeyAlias = System.getenv("HAYAG_RELEASE_KEY_ALIAS")?.trim()?.takeIf(String::isNotEmpty)
    ?: localProperties.getProperty("RELEASE_KEY_ALIAS", "release").trim()

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.vsudcst.hayag"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.vsudcst.hayag"
        minSdk = 26
        targetSdk = 37
        versionCode = 4
        versionName = "1.1.1"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        buildConfigField(
            "String",
            "SUPABASE_URL",
            "\"$supabaseUrl\""
        )

        buildConfigField(
            "String",
            "SUPABASE_PUBLISHABLE_KEY",
            "\"$supabasePublishableKey\""
        )

        buildConfigField(
            "String",
            "GOOGLE_WEB_CLIENT_ID",
            "\"${localProperties.getProperty("GOOGLE_WEB_CLIENT_ID", "")}\""
        )
        buildConfigField("String", "HAYAG_API_BASE_URL", "\"$secureApiUrl\"")
    }

    signingConfigs {
        create("release") {
            storeFile = releaseStoreFile
            storePassword = releaseStorePassword
            keyPassword = releaseKeyPassword
            keyAlias = releaseKeyAlias
        }
    }

    buildTypes {
        debug {
            buildConfigField("String", "HAYAG_API_BASE_URL", "\"$hayagApiUrl\"")
        }
        release {
            signingConfig = signingConfigs.getByName("release")
            optimization {
                enable = true
                // Exclude kotlin.** so R8 does not repackage Kotlin stdlib facade subclasses
                // (e.g. StringsKt__StringBuilderKt) away from package-private superclasses.
                packageScope = setOf("androidx.**", "kotlinx.**")
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }

    buildFeatures {
        buildConfig = true
        compose = true
    }
}

dependencies {
    implementation(libs.androidx.activity.ktx)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.core.ktx)
    implementation(libs.material)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.ui)
    implementation(libs.compose.material3)
    implementation(libs.compose.ui.tooling.preview)
    debugImplementation(libs.compose.ui.tooling)
    testImplementation(libs.junit)
    testImplementation(libs.ktor.client.mock)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.compose.ui.test.junit4)
    debugImplementation(libs.compose.ui.test.manifest)
    // Supabase
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.core)

    // Ktor
        implementation(libs.ktor.client.android)

    // Google Credential Manager
        implementation(libs.androidx.credentials)
        implementation(libs.androidx.credentials.play.services.auth)

    // Google ID
        implementation(libs.googleid)
}
