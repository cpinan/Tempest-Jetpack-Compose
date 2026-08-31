import org.jetbrains.kotlin.gradle.dsl.JvmTarget
import java.util.Properties

/**
 * Release signing, read from a `keystore.properties` at the repo root that is git-ignored and
 * never published. Absent on a fresh clone or in CI, in which case the release variant simply
 * builds unsigned rather than failing the whole configuration phase -- anyone can still build and
 * study this project without owning the signing key.
 */
val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) keystorePropertiesFile.inputStream().use { load(it) }
}

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

android {
    namespace = "com.carlospinan.tempest.atari"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.carlospinan.tempest.atari"
        minSdk = 26
        targetSdk = 35
        // Scheme: MAJOR*10000 + MINOR*100 + PATCH, so 1.0.0 -> 10000 and the code is derivable
        // from the name by hand at upload time, which is the moment it has to be right.
        versionCode = 10000
        versionName = "1.0.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (keystoreProperties.isNotEmpty()) {
            create("release") {
                storeFile = file(keystoreProperties.getProperty("storeFile"))
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            // R8 stays off deliberately. This repository is read as much as it is run -- a
            // stack trace from a released build should name the real class, and the tutorial
            // quotes these classes by name. The whole APK is a few MB either way.
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            signingConfig = signingConfigs.findByName("release")
        }
    }

    /**
     * Release artefacts are named `<versionCode>-<versionName>-<buildType>.apk`.
     *
     * Gradle's default `app-release.apk` is byte-identical in name for every build ever made, so a
     * folder of them is unsortable and the one fact that must be right at upload -- the version
     * code, which may only ever increase -- is the one fact the filename does not carry.
     */
    applicationVariants.all {
        outputs.all {
            (this as com.android.build.gradle.internal.api.BaseVariantOutputImpl).outputFileName =
                "$versionCode-$versionName-$name.apk"
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    buildFeatures {
        compose = true
    }

    lint {
        // Lint's own MultipleAwaitPointerEventScopesDetector crashes (NoClassDefFoundError) on
        // this AGP/Compose-UI version when analyzing awaitPointerEventScope-based press-and-hold
        // gesture code (GameScreen.kt's fire button, Phase 5). This is a bug in the lint tool
        // itself, not a finding about our code -- Android Lint's own crash output suggests this
        // exact disable as the workaround. Revisit if/when the AGP/Compose BOM upgrades past the
        // broken detector version.
        disable += "MultipleAwaitPointerEventScopes"
        // MutableCollectionMutableStateDetector crashes (NoClassDefFoundError) in Phase 9b's
        // GameScreen.kt when analyzing mutableStateOf() usage. Same category of lint tool bug.
        disable += "MutableCollectionMutableState"
    }

    sourceSets {
        named("main") {
            kotlin.srcDirs("src/main/kotlin")
        }
        named("test") {
            kotlin.srcDirs("src/test/kotlin")
        }
        named("androidTest") {
            kotlin.srcDirs("src/androidTest/kotlin")
        }
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.navigation.compose)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.kotlinx.coroutines.android)

    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)

    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.test.ext.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.ui.test.junit4)
    androidTestImplementation(libs.androidx.navigation.testing)
    androidTestImplementation(libs.kotlinx.coroutines.test)

    debugImplementation(libs.androidx.ui.tooling)
    debugImplementation(libs.androidx.ui.test.manifest)
}
