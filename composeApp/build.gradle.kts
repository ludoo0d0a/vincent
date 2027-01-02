import java.util.Properties

plugins {
    alias(libs.plugins.kotlinMultiplatform)
    alias(libs.plugins.androidApplication)
    alias(libs.plugins.composeMultiplatform)
    alias(libs.plugins.composeCompiler)
    alias(libs.plugins.ksp)
    alias(libs.plugins.google.services)
    alias(libs.plugins.kotlinSerialization)
}

// Secrets read from local.properties, gradle properties, or environment variables.
// Key lookup is case-insensitive (checks key and key.lowercase()).
// Specifically for GEMINI_API_KEY, it also checks for "gemoni_api_key".
val localProps = Properties().apply {
    val f = rootProject.file("local.properties")
    if (f.exists()) f.inputStream().use { load(it) }
}
fun secret(key: String): String {
    val keys = mutableListOf(key, key.lowercase(), key.uppercase()).distinct()
    for (k in keys) {
        val v = localProps.getProperty(k)
            ?: project.findProperty(k)?.toString()
            ?: System.getenv(k)
        if (!v.isNullOrBlank()) return v
    }
    return ""
}

fun buildConfigString(value: String): String =
    "\"" + value.trim().replace("\\", "\\\\").replace("\"", "\\\"") + "\""

fun secretFlag(key: String): Boolean =
    when (secret(key).trim().lowercase()) {
        "true", "1", "yes" -> true
        else -> false
    }

// On CI, the google-services.json is provided via an environment variable or local.properties.
// This block writes it to the expected location before the Google Services plugin runs.
secret("GOOGLE_SERVICES_JSON").takeIf { it.isNotBlank() }?.let { json ->
    val target = project.file("google-services.json")
    if (!target.exists()) {
        target.writeText(json)
    }
}

// Version is managed in playstore/version.properties (CI env overrides it).
val versionPropsFile = rootProject.file("playstore/version.properties")
val versionProps = Properties().apply {
    if (versionPropsFile.exists()) versionPropsFile.inputStream().use { load(it) }
}

kotlin {
    jvmToolchain(21)

    androidTarget()

    sourceSets {
        commonMain.dependencies {
            implementation(libs.compose.runtime)
            implementation(libs.compose.foundation)
            implementation(libs.compose.material3)
            implementation(libs.compose.material.icons.extended)
            implementation(libs.compose.ui)
            implementation(libs.compose.components.resources)
            implementation(libs.kotlinx.coroutines.core)
            implementation(libs.kotlinx.serialization.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.kotlinx.serialization.json)
        }
        androidMain.dependencies {
            implementation(libs.compose.ui.tooling)
            implementation(libs.androidx.activity.compose)
            implementation(libs.androidx.room.runtime)
            implementation(libs.androidx.room.ktx)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.androidx.credentials)
            implementation(libs.androidx.credentials.play.services)
            implementation(libs.google.identity.googleid)
            implementation(libs.firebase.auth)
            implementation(libs.firebase.firestore)
            implementation(libs.firebase.appcheck)
            implementation(libs.firebase.appcheck.playintegrity)
            implementation(libs.kotlinx.coroutines.play.services)
            implementation(libs.google.code.scanner)
            // Default: unbundled Play Services OCR (production). E2E CI may pass
            // -Pvincent.e2e.bundledOcr=true when the emulator cannot download the model.
            if (findProperty("vincent.e2e.bundledOcr")?.toString() == "true") {
                implementation(libs.google.mlkit.text.recognition.bundled)
            } else {
                implementation(libs.google.mlkit.text.recognition)
            }
            // Bundled barcode model for live scan + e2e (offline EAN/UPC).
            implementation(libs.google.mlkit.barcode.scanning)
            implementation(libs.androidx.exifinterface)
            implementation(libs.androidx.camera.core)
            implementation(libs.androidx.camera.camera2)
            implementation(libs.androidx.camera.lifecycle)
            implementation(libs.androidx.camera.view)
            implementation("fr.geoking.tools:in-app-update")
            implementation(libs.coil.compose)
            // ARCore (Google Play Services for AR) + SceneView (Filament + Compose)
            // for the offline AR cellar screen. Android target only.
            implementation(libs.google.arcore)
            implementation(libs.sceneview.arsceneview)
            // BoofCV (pure JVM, no NDK): square-binary fiducial detection + pose for the
            // hybrid marker AR mode. boofcv-android adds GrayU8 <-> Bitmap conversion.
            implementation(libs.boofcv.core)
            implementation(libs.boofcv.android)
            implementation(libs.google.mediapipe.tasks.genai)
            implementation(libs.androidx.security.crypto)
            implementation(libs.osmdroid.android)
            implementation(libs.revenuecat.purchases)
        }
        androidInstrumentedTest.dependencies {
            implementation(libs.androidx.test.runner)
            implementation(libs.androidx.test.rules)
            implementation(libs.androidx.test.ext.junit)
            implementation(libs.kotlinx.coroutines.android)
            implementation(libs.kotlinx.serialization.json)
        }
    }
}

android {
    namespace = "fr.geoking.vincent"
    compileSdk = libs.versions.android.compileSdk.get().toInt()

    // deepboof:io (via BoofCV) pulls protobuf-java, which clashes with Firestore's protobuf-javalite.
    // Keep it on androidLintTool: lint's GooglePlaySdkIndex needs protobuf-java.
    // fuel-android (via SceneView) pulls kotlin-android-extensions-runtime, which clashes with
    // kotlin-parcelize-runtime from RevenueCat.
    configurations.configureEach {
        if (name != "androidLintTool") {
            exclude(group = "com.google.protobuf", module = "protobuf-java")
        }
        exclude(group = "org.jetbrains.kotlin", module = "kotlin-android-extensions-runtime")
    }

    defaultConfig {
        applicationId = "fr.geoking.vincent"
        minSdk = libs.versions.android.minSdk.get().toInt()
        targetSdk = libs.versions.android.targetSdk.get().toInt()
        // CI overrides these via env so Play always gets an increasing versionCode.
        versionCode = (System.getenv("VERSION_CODE") ?: versionProps.getProperty("versionCode") ?: "1").toInt()
        versionName = (System.getenv("VERSION_NAME")?.takeIf { it.isNotBlank() } ?: versionProps.getProperty("versionName") ?: "1.0").removePrefix("v")
        buildConfigField("String", "WEB_CLIENT_ID", "\"${secret("WEB_CLIENT_ID")}\"")
        // AI calls go through the Cloudflare Worker proxy (key held server-side).
        // Set by ./scripts/setup-ai-proxy.sh (local.properties) or the CI secret.
        buildConfigField("String", "AI_PROXY_URL", "\"${secret("AI_PROXY_URL")}\"")
        // Feature flags: AI/LLM, AR, reference catalogs default off; origins map on by default.
        // Optional overrides in local.properties / CI env (true|false).
        buildConfigField("Boolean", "AI_ENABLED", secret("AI_ENABLED").ifBlank { "false" })
        buildConfigField("Boolean", "AR_ENABLED", secret("AR_ENABLED").ifBlank { "false" })
        buildConfigField("Boolean", "ORIGINS_MAP_ENABLED", secret("ORIGINS_MAP_ENABLED").ifBlank { "true" })
        buildConfigField("Boolean", "REFERENCE_CATALOGS_ENABLED", secret("REFERENCE_CATALOGS_ENABLED").ifBlank { "false" })
        // Cloud Firestore sync (bottles/racks/…). Optional CLOUD_SYNC in
        // local.properties / CI env (true|false); defaults to disabled.
        buildConfigField("Boolean", "CLOUD_SYNC", secret("CLOUD_SYNC").ifBlank { "false" })
        // V1.1 monetization (RevenueCat). Blank API key → unrestricted (no cap/paywall).
        // Caps activate only when MONETIZATION_ENABLED (default true) AND the key is set.
        buildConfigField("String", "REVENUECAT_GOOGLE_API_KEY", buildConfigString(secret("REVENUECAT_GOOGLE_API_KEY")))
        buildConfigField("Boolean", "MONETIZATION_ENABLED", secret("MONETIZATION_ENABLED").let { it.isBlank() || secretFlag("MONETIZATION_ENABLED") }.toString())
        // Optional affiliate settings for price-comparator links (blank = clean non-affiliate URLs).
        buildConfigField("String", "AFFILIATE_AMAZON_TAG", buildConfigString(secret("AFFILIATE_AMAZON_TAG")))
        buildConfigField("String", "AFFILIATE_COMPARATOR_PARAMS", buildConfigString(secret("AFFILIATE_COMPARATOR_PARAMS")))
        // Wine data provider credentials/source. "xxx" placeholders mean "not
        // configured": the matching providers stay inert until a real value is set
        // via local.properties / gradle properties / CI env.
        buildConfigField("String", "GRAPEMINDS_API_KEY", "\"${secret("GRAPEMINDS_API_KEY").ifBlank { "xxx" }}\"")
        // Optional CDN / mirror for the on-device Gemma .task file. Blank → Hugging Face default.
        buildConfigField("String", "GEMMA_MODEL_URL", "\"${secret("GEMMA_MODEL_URL")}\"")
        // Developer UI: on for debug builds; off for release / Play Store by default.
        // Debug can still opt via local.properties DEBUG_DEV (redundant with BuildConfig.DEBUG).
        buildConfigField("boolean", "DEBUG_DEV", "false")
        // Short commit for debug_scan_overlay (one screenshot diagnoses the build).
        val gitSha = providers.exec {
            commandLine("git", "rev-parse", "--short", "HEAD")
            workingDir = rootProject.projectDir
            isIgnoreExitValue = true
        }.standardOutput.asText.get().trim().ifBlank { "unknown" }
        buildConfigField("String", "GIT_SHA", "\"${gitSha.replace("\"", "")}\"")
        // True only when CI rebuilds with -Pvincent.e2e.bundledOcr=true (emulator model fallback).
        buildConfigField(
            "boolean",
            "E2E_BUNDLED_OCR",
            (findProperty("vincent.e2e.bundledOcr")?.toString() == "true").toString(),
        )
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        testInstrumentationRunnerArguments["additionalTestOutputDir"] =
            "/sdcard/Android/data/fr.geoking.vincent/files/e2e-out"
    }

    testOptions {
        animationsDisabled = true
    }

    buildFeatures {
        buildConfig = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }

    // Release signing is driven by local.properties, gradle properties or env vars (set by the release workflow from
    // repository secrets). Absent locally → release stays unsigned, debug is fine.
    val keystorePath = secret("KEYSTORE_FILE")
    signingConfigs {
        create("release") {
            if (keystorePath.isNotBlank()) {
                storeFile = file(keystorePath)
                storePassword = secret("KEYSTORE_PASSWORD")
                keyAlias = secret("KEY_ALIAS")
                keyPassword = secret("KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        // The Gemini key is surfaced via BuildConfig.GEMINI_API_KEY.
        // It can be provided in local.properties, gradle properties, or as an env var.
        // Also supports "gemoni_api_key" for historical compatibility.
        val geminiKey = secret("GEMINI_API_KEY").ifBlank { secret("gemoni_api_key") }

        getByName("debug") {
            buildConfigField("String", "GEMINI_API_KEY", "\"$geminiKey\"")
            // local.properties / CI: DEBUG_DEV=true (optional; BuildConfig.DEBUG already gates UI).
            buildConfigField("boolean", "DEBUG_DEV", secretFlag("DEBUG_DEV").toString())
        }
        getByName("release") {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
            )
            buildConfigField("String", "GEMINI_API_KEY", "\"$geminiKey\"")
            // Play Store AABs must not ship developer UI. Do not read DEBUG_DEV from
            // local.properties here — a local DEBUG_DEV=true would otherwise bake into release.
            buildConfigField("boolean", "DEBUG_DEV", "false")
            if (keystorePath.isNotBlank()) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    dependencies {
        implementation(platform(libs.firebase.bom))
    }
}

// Room annotation processing for the Android target (entities/DAO live in androidMain).
dependencies {
    add("kspAndroid", libs.androidx.room.compiler)
    // Debug-only App Check provider so local/dev builds can mint debug tokens
    // (register the printed debug token in the Firebase console). Release uses Play Integrity.
    add("debugImplementation", libs.firebase.appcheck.debug)
}
