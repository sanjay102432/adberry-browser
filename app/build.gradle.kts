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
        versionCode = 18
        versionName = "2.6.0"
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
}
