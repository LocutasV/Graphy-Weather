import java.io.FileInputStream
import java.util.Properties

plugins {
    id("com.android.application")
}

val appId: String = providers.gradleProperty("graphyweather.applicationId").get()
val projectUrl: String = providers.gradleProperty("graphyweather.projectUrl").get()
val userAgentContact: String = providers.gradleProperty("graphyweather.userAgentContact").get()

// ---------------------------------------------------------------------------
// Optional release signing.
//
// Nothing secret is stored in the repository. Release signing is only set up
// when a keystore is provided, either by a local, git-ignored file
// "keystore.properties" at the repository root, or by environment variables
// (used by the GitHub workflow). Without a keystore, "assembleRelease"
// produces an *unsigned* APK, which is exactly what F-Droid builds and then
// compares with your signed APK (reproducible build verification).
//
// keystore.properties format:
//   storeFile=/absolute/path/to/release.jks
//   storePassword=...
//   keyAlias=...
//   keyPassword=...
// ---------------------------------------------------------------------------
val keystoreProperties = Properties().apply {
    val f = rootProject.file("keystore.properties")
    if (f.exists()) FileInputStream(f).use { load(it) }
}

fun signingValue(propKey: String, envKey: String): String? =
    keystoreProperties.getProperty(propKey) ?: System.getenv(envKey)

val releaseStoreFile = signingValue("storeFile", "GRAPHYWEATHER_KEYSTORE_FILE")?.let { file(it) }
val hasReleaseKey = releaseStoreFile != null && releaseStoreFile.exists()

android {
    // The Java package / namespace is kept from the original project so the
    // history of the code stays easy to compare with upstream.
    namespace = "net.gitsaibot.af"
    compileSdk = 36

    defaultConfig {
        applicationId = appId
        minSdk = 29
        targetSdk = 36

        // Fixed, committed values: F-Droid needs them to be reproducible.
        // Increase both for every release (and add a fastlane changelog
        // fastlane/metadata/android/en-US/changelogs/<versionCode>.txt).
        versionCode = 1
        versionName = "1.0.0"

        buildConfigField("String", "USER_AGENT_CONTACT", "\"" + userAgentContact + "\"")
        buildConfigField("String", "PROJECT_URL", "\"" + projectUrl + "\"")
    }

    signingConfigs {
        if (hasReleaseKey) {
            create("release") {
                storeFile = releaseStoreFile
                storePassword = signingValue("storePassword", "GRAPHYWEATHER_KEYSTORE_PASSWORD")
                keyAlias = signingValue("keyAlias", "GRAPHYWEATHER_KEY_ALIAS")
                keyPassword = signingValue("keyPassword", "GRAPHYWEATHER_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            if (hasReleaseKey) {
                signingConfig = signingConfigs.getByName("release")
            }
            // Remove unused library code and resources: much smaller APK.
            // R8 is deterministic for identical inputs, so this is fine for
            // reproducible builds.
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.txt"
            )
            // Do not embed META-INF/version-control-info.textproto: it
            // depends on the git checkout and breaks reproducibility.
            vcsInfo.include = false
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
        }
    }

    // Do not add the (Google-encrypted) dependency metadata block to the APK
    // signing block. F-Droid requires this to be disabled.
    dependenciesInfo {
        includeInApk = false
        includeInBundle = false
    }

    buildFeatures {
        viewBinding = true
        buildConfig = true
    }

    lint {
        abortOnError = false
    }

    testOptions {
        // Android classes (Log, Uri...) return default values in plain JVM unit tests
        unitTests.isReturnDefaultValues = true
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

// The baseline profile (assets/dexopt/baseline.prof[m]) that AGP generates from
// androidx.profileinstaller is known to differ between build machines. It only
// speeds up the first app start a little, so it is disabled for reproducible
// builds (as recommended in the F-Droid reproducible builds documentation).
tasks.configureEach {
    if (name.contains("ArtProfile")) {
        enabled = false
    }
}

dependencies {
    implementation("androidx.core:core:1.17.0")
    implementation("androidx.appcompat:appcompat:1.7.1")
    implementation("androidx.constraintlayout:constraintlayout:2.2.1")
    implementation("androidx.preference:preference:1.2.1")
    implementation("com.google.code.gson:gson:2.13.2")
    implementation("com.google.android.material:material:1.13.0")
    implementation("androidx.lifecycle:lifecycle-viewmodel:2.10.0")
    implementation("androidx.lifecycle:lifecycle-livedata:2.10.0")
    implementation("androidx.activity:activity:1.12.2")
    implementation("androidx.work:work-runtime:2.11.0")

    testImplementation("junit:junit:4.13.2")
    // Real org.json for unit tests (the Android one is only a stub on the JVM)
    testImplementation("org.json:json:20240303")
}
