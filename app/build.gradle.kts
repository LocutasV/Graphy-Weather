import java.io.FileInputStream
import java.io.FileNotFoundException
import java.util.Properties

plugins {
    id("com.android.application")
}

fun getKey(key: String): String {
    val fl = rootProject.file("key.properties")
    if (fl.exists()) {
        val properties = Properties()
        properties.load(FileInputStream(fl))
        return properties.getProperty(key)
    } else {
        throw FileNotFoundException()
    }
}

// Build number from GitHub Actions, so every new APK installs as an update
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "0").toInt()

// Clé de signature : fournie par les Secrets GitHub (variables d'environnement), jamais rangée dans le dépôt.
// Sans elle (copie du dépôt, ordinateur), l'APK est signé avec la clé de débogage et ne remplace pas l'app installée.
val releaseKeystore = System.getenv("AFWIND_KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }

android {
    namespace = "net.gitsaibot.af"
    compileSdk = 36

    defaultConfig {
        applicationId = "net.auborddulit.afwind"
        minSdk = 29
        targetSdk = 36
        versionCode = 100 + buildNumber
        versionName = "1.0.$buildNumber"
        buildConfigField("String", "USER_AGENT", "\"" + getKey("user_agent") + "\"")
        buildConfigField("String", "API_KEY", "\"" + getKey("apiKey") + "\"")
    }

    signingConfigs {
        create("release") {
            if (releaseKeystore != null) {
                storeFile = releaseKeystore
                storePassword = System.getenv("AFWIND_STORE_PASSWORD")
                keyAlias = System.getenv("AFWIND_KEY_ALIAS")
                keyPassword = System.getenv("AFWIND_KEY_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            signingConfig = if (releaseKeystore != null) signingConfigs.getByName("release")
                            else signingConfigs.getByName("debug")
            // Remove unused library code and resources: much smaller APK
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.txt"
            )
        }
        debug {
            isMinifyEnabled = false
            applicationIdSuffix = ".debug"
        }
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
        // Robolectric (Android simulé) a besoin des ressources de l'app : textes, thèmes, mises en page
        unitTests.isIncludeAndroidResources = true
    }

    compileOptions {
        sourceCompatibility(JavaVersion.VERSION_17)
        targetCompatibility(JavaVersion.VERSION_17)
    }
}

dependencies {
    // Kit graphisme commun : couleurs @color/kit_…, police Outfit et textes @string/kit_…
    implementation(project(":kit-base"))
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
    // Android simulé sur l'ordinateur : teste la base de données, les réglages et les écrans sans téléphone
    testImplementation("org.robolectric:robolectric:4.18.1")
    testImplementation("androidx.test:core:1.7.0")
}
