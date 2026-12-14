import java.util.Properties

plugins {
    id("com.android.application")
}

/*
 * Signing is intentionally NOT hard-coded. Provide the keystore and passwords
 * through environment variables (CI) or local.properties (which is git-ignored):
 *
 *   adberry.keystore=/absolute/path/to/keystore.jks
 *   adberry.storePassword=...
 *   adberry.keyAlias=...
 *   adberry.keyPassword=...
 *
 * or ADBERRY_KEYSTORE / ADBERRY_STORE_PASSWORD / ADBERRY_KEY_ALIAS / ADBERRY_KEY_PASSWORD.
 * Without them, `assembleRelease` produces an unsigned APK.
 */
val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) {
        file.inputStream().use { load(it) }
    }
}

fun signingValue(propKey: String, envKey: String): String? =
    System.getenv(envKey) ?: localProps.getProperty(propKey)

val keystoreFile = rootProject.file(
    signingValue("adberry.keystore", "ADBERRY_KEYSTORE") ?: "keystore.jks"
)
val storePass = signingValue("adberry.storePassword", "ADBERRY_STORE_PASSWORD") ?: ""
val alias = signingValue("adberry.keyAlias", "ADBERRY_KEY_ALIAS") ?: ""
val keyPass = signingValue("adberry.keyPassword", "ADBERRY_KEY_PASSWORD") ?: ""
val canSign = keystoreFile.exists() && storePass.isNotEmpty()
        && alias.isNotEmpty() && keyPass.isNotEmpty()

android {
    namespace = "com.samosa.minitube"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.samosa.minitube"
        minSdk = 26
        targetSdk = 36
        versionCode = 19
        versionName = "2.7.0"

        ndk {
            // The media engine ships ~50 MB of native libraries per ABI.
            // arm64 covers every Android 8+ phone this build targets.
            abiFilters += listOf("arm64-v8a", "armeabi-v7a")
        }
    }

    signingConfigs {
        if (canSign) {
            create("release") {
                storeFile = keystoreFile
                storePassword = storePass
                keyAlias = alias
                keyPassword = keyPass
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (canSign) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        buildConfig = false
    }

    androidResources {
        localeFilters += listOf("en")
    }

    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    packaging {
        jniLibs {
            // The bundled Python/FFmpeg executables are unpacked from the APK
            // at first launch, so they must stay as real files on disk.
            useLegacyPackaging = true
        }
        resources.excludes += setOf(
            "META-INF/*.version",
            "META-INF/*.kotlin_module",
            "DebugProbesKt.bin",
            "kotlin/**"
        )
    }
}

dependencies {
    implementation("androidx.webkit:webkit:1.14.0")
    implementation("androidx.core:core:1.8.0")
    implementation("androidx.documentfile:documentfile:1.0.1")

    // yt-dlp + bundled Python + FFmpeg for the in-browser media downloader.
    val youtubedl = "0.18.1"
    implementation("io.github.junkfood02.youtubedl-android:library:$youtubedl")
    implementation("io.github.junkfood02.youtubedl-android:ffmpeg:$youtubedl")
}
