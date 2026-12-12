import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

android {
    namespace = "com.muhammadfadhil0.calories"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.muhammadfadhil0.calories"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Kept in local.properties so keys stay out of git.
        val local = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
        }
        fun field(name: String) = buildConfigField("String", name, "\"${local.getProperty(name, "")}\"")
        field("SUPABASE_URL")
        field("SUPABASE_PUBLISHABLE_KEY")
        field("GOOGLE_WEB_CLIENT_ID")
        // Google's public test IDs until real ones are put in local.properties; test ads earn nothing.
        val admobAppId = local.getProperty("ADMOB_APP_ID", "ca-app-pub-3940256099942544~3347511713")
        manifestPlaceholders["admobAppId"] = admobAppId
        buildConfigField(
            "String", "ADMOB_REWARDED_ID",
            "\"${local.getProperty("ADMOB_REWARDED_ID", "ca-app-pub-3940256099942544/5224354917")}\""
        )
    }

    // Optional release signing. The file is gitignored; without it the release build stays unsigned.
    val keystoreFile = rootProject.file("keystore.properties")
    val keystore = Properties().apply {
        if (keystoreFile.exists()) keystoreFile.inputStream().use(::load)
    }
    signingConfigs {
        if (keystoreFile.exists()) {
            create("release") {
                storeFile = rootProject.file(
                    keystore.getProperty("storeFile") ?: error("keystore.properties needs storeFile")
                )
                storePassword = keystore.getProperty("storePassword")
                    ?: error("keystore.properties needs storePassword")
                keyAlias = keystore.getProperty("keyAlias") ?: error("keystore.properties needs keyAlias")
                keyPassword = keystore.getProperty("keyPassword")
                    ?: error("keystore.properties needs keyPassword")
            }
        } else {
            project.logger.lifecycle("keystore.properties not found: release APK will be unsigned.")
        }
    }

    buildTypes {
        debug {
            // Real ad units only in release: tapping your own live ads breaks AdMob policy.
            buildConfigField("String", "ADMOB_REWARDED_ID", "\"ca-app-pub-3940256099942544/5224354917\"")
        }
        release {
            optimization {
                enable = true
            }
            proguardFiles("proguard-rules.pro")
            if (keystoreFile.exists()) signingConfig = signingConfigs.getByName("release")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
        // The Anthropic SDK uses java.time, which needs desugaring below API 26.
        isCoreLibraryDesugaringEnabled = true
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material3.adaptive.navigation.suite)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.mlkit.image.labeling)
    implementation(libs.anthropic.java)
    implementation(platform(libs.supabase.bom))
    implementation(libs.supabase.auth)
    implementation(libs.supabase.postgrest)
    implementation(libs.supabase.storage)
    implementation(libs.ktor.client.okhttp)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.androidx.credentials)
    implementation(libs.androidx.credentials.play.services)
    implementation(libs.googleid)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.play.services.ads)
    coreLibraryDesugaring(libs.desugar.jdk.libs)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    testImplementation(libs.junit)
    testImplementation(libs.org.json)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}