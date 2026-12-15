import com.android.build.api.variant.impl.VariantOutputImpl
import java.time.LocalDate
import java.time.format.DateTimeFormatter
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
        versionCode = 4
        versionName = "1.3"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // Kept in local.properties so keys stay out of git.
        val local = Properties().apply {
            rootProject.file("local.properties").takeIf { it.exists() }?.inputStream()?.use(::load)
        }
        fun field(name: String) = buildConfigField("String", name, "\"${local.getProperty(name, "")}\"")
        field("SUPABASE_URL")
        field("SUPABASE_PUBLISHABLE_KEY")
        field("GOOGLE_WEB_CLIENT_ID")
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
        release {
            optimization {
                enable = true
            }
            proguardFiles("proguard-rules.pro")
            // Phones only: the x86 ML Kit libraries are for emulators and push the APK past Supabase's 50 MB limit.
            ndk { abiFilters += listOf("arm64-v8a", "armeabi-v7a") }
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

// Release APK: calories_<versionName>_<ddMMyyyy>.apk
val buildDate: String = LocalDate.now().format(DateTimeFormatter.ofPattern("ddMMyyyy"))
androidComponents {
    onVariants(selector().withBuildType("release")) { variant ->
        variant.outputs.forEach { output ->
            // outputFileName is only on the impl class; AGP has no public API for it.
            (output as VariantOutputImpl).outputFileName.set(
                output.versionName.map { "calories_${it}_$buildDate.apk" }
            )
        }
    }
}

// After assembleRelease, print the APK folder and open it in Finder (skip with -PnoOpenOutput).
tasks.matching { it.name == "assembleRelease" }.configureEach {
    // Locals only: the configuration cache can't serialize references to the build script.
    val outputDir = layout.buildDirectory.dir("outputs/apk/release")
    val openOutput = !providers.gradleProperty("noOpenOutput").isPresent && System.getenv("CI") == null
    doLast {
        val dir = outputDir.get().asFile
        dir.listFiles { f -> f.extension == "apk" }?.forEach { println("APK: ${it.absolutePath}") }
        if (openOutput && System.getProperty("os.name").startsWith("Mac")) {
            ProcessBuilder("open", dir.absolutePath).start()
        }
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
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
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