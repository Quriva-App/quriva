import org.jetbrains.kotlin.gradle.dsl.JvmTarget

// Dev prereleases can skip R8 when the build host cannot keep a 40-minute
// minify task alive. Production release builds keep minification enabled.
val fastDevRelease = providers.gradleProperty("qurivaFastDevRelease").isPresent

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.quriva.app"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.quriva.app"
        minSdk = 24
        targetSdk = 36
        versionCode = 42
        versionName = "5.0"
        buildConfigField("String", "UPDATE_REPOSITORY", "\"Quriva-App/quriva\"")

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            // Signed with the same key as previous builds so existing installs
            // can update in place. This is a side-loaded open source app.
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
        create("devRelease") {
            initWith(getByName("release"))
            if (fastDevRelease) {
                isMinifyEnabled = false
                isShrinkResources = false
            }
            applicationIdSuffix = ".dev"
            buildConfigField("String", "UPDATE_REPOSITORY", "\"LT-SYAII/quriva\"")
            resValue("string", "app_name", "Quriva Dev")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions.unitTests.isIncludeAndroidResources = true
    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// The separately installed preview keeps its published version and update channel.
androidComponents {
    onVariants(selector().withBuildType("devRelease")) { variant ->
        variant.outputs.forEach { output ->
            output.versionCode.set(41)
            output.versionName.set("2.8.0-dev.29")
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    val composeBom = platform("androidx.compose:compose-bom:2026.02.01")
    implementation(composeBom)

    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.core:core-splashscreen:1.0.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.7")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.ui:ui-tooling-preview")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    implementation("androidx.work:work-runtime-ktx:2.10.0")
    implementation("androidx.media3:media3-exoplayer:1.11.1")
    implementation("androidx.media3:media3-session:1.11.1")
    implementation("io.github.kyant0:backdrop:1.0.6")
    implementation("io.coil-kt:coil-compose:2.7.0")

    debugImplementation("androidx.compose.ui:ui-tooling")
    debugImplementation("androidx.compose.ui:ui-test-manifest")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.robolectric:robolectric:4.16")
}
