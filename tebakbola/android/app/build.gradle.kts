import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.google.services) apply false
}

// Push notification baru aktif setelah google-services.json dari Firebase ditaruh di folder ini.
if (file("google-services.json").exists()) apply(plugin = "com.google.gms.google-services")

val localProperties = Properties().apply {
    rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
}
fun config(name: String): String = localProperties.getProperty(name) ?: System.getenv(name) ?: ""

android {
    namespace = "com.tebakbola.app"
    compileSdk { version = release(37) { minorApiLevel = 1 } }

    defaultConfig {
        applicationId = "com.slwskor.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 10
        versionName = "1.4.0"
        buildConfigField("boolean", "DEMO", "false")
        buildConfigField("String", "SUPABASE_URL", "\"${config("SUPABASE_URL")}\"")
        buildConfigField("String", "SUPABASE_KEY", "\"${config("SUPABASE_KEY")}\"")
        buildConfigField("String", "GOOGLE_WEB_CLIENT_ID", "\"${config("GOOGLE_WEB_CLIENT_ID")}\"")
    }

    // Kunci uji bersama, sengaja ikut di-commit: SHA-1-nya terdaftar di Google Sign-In, jadi harus sama di semua mesin.
    signingConfigs.getByName("debug") {
        storeFile = file("debug.keystore")
    }
    // Kunci upload Play Store: berkas dan sandinya hanya ada di local.properties dan cadangan pengelola.
    if (config("UPLOAD_STORE_FILE").isNotBlank()) {
        signingConfigs.create("upload") {
            storeFile = rootProject.file(config("UPLOAD_STORE_FILE"))
            storePassword = config("UPLOAD_PASSWORD")
            keyAlias = "upload"
            keyPassword = config("UPLOAD_PASSWORD")
        }
    }

    buildTypes {
        debug {
            // ID uji resmi Google. Mengklik iklan asli saat pengembangan bisa membuat akun AdMob diblokir.
            manifestPlaceholders["admobAppId"] = "ca-app-pub-3940256099942544~3347511713"
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"ca-app-pub-3940256099942544/1033173712\"")
            buildConfigField("String", "ADMOB_BANNER_ID", "\"ca-app-pub-3940256099942544/9214589741\"")
        }
        // Aplikasi terpisah dengan data contoh, tanpa Supabase dan login: ./gradlew assembleDemo
        create("demo") {
            initWith(getByName("debug"))
            matchingFallbacks += "debug"
            applicationIdSuffix = ".demo"
            buildConfigField("boolean", "DEMO", "true")
        }
        release {
            signingConfig = signingConfigs.findByName("upload")
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            manifestPlaceholders["admobAppId"] = config("ADMOB_APP_ID")
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"${config("ADMOB_REWARDED_ID")}\"")
            buildConfigField("String", "ADMOB_INTERSTITIAL_ID", "\"${config("ADMOB_INTERSTITIAL_ID")}\"")
            buildConfigField("String", "ADMOB_BANNER_ID", "\"${config("ADMOB_BANNER_ID")}\"")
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
}

// Tolak build release dengan konfigurasi kosong, daripada merilis aplikasi yang crash saat dibuka.
val missingReleaseConfig = listOf(
    "SUPABASE_URL", "SUPABASE_KEY", "GOOGLE_WEB_CLIENT_ID",
    "ADMOB_APP_ID", "ADMOB_REWARDED_ID", "ADMOB_INTERSTITIAL_ID", "ADMOB_BANNER_ID",
).filter { config(it).isBlank() }
val checkReleaseConfig = tasks.register("checkReleaseConfig") {
    val missing = missingReleaseConfig
    doLast { check(missing.isEmpty()) { "Isi dulu di local.properties: ${missing.joinToString()}" } }
}
tasks.matching { it.name == "preReleaseBuild" }.configureEach { dependsOn(checkReleaseConfig) }

dependencies {
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material3)
    implementation(libs.compose.icons)
    implementation(libs.androidx.core)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.browser)

    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play)
    implementation(libs.googleid)

    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.ktor.okhttp)
    implementation(libs.kotlinx.serialization)

    implementation(libs.coil.compose)
    implementation(libs.coil.network)
    implementation(libs.play.ads)
    implementation(platform(libs.firebase.bom))
    implementation(libs.firebase.messaging)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
}
