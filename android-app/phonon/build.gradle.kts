plugins {
  alias(libs.plugins.android.application)
  alias(libs.plugins.compose.compiler)
}

android {
    namespace = "com.novelarrow.phonon"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.novelarrow.phonon"
        minSdk = 26
        targetSdk = 36
        versionCode = 2
        versionName = "1.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        ndk {
            abiFilters += listOf("arm64-v8a", "x86_64")
        }
    }

    signingConfigs {
        create("release") {
            storeFile = file("../app/keystore/release.keystore")
            storePassword = providers.environmentVariable("KEYSTORE_PASSWORD")
                .orElse(providers.gradleProperty("KEYSTORE_PASSWORD"))
                .getOrElse("novelarrow")
            keyAlias = providers.environmentVariable("KEY_ALIAS")
                .orElse(providers.gradleProperty("KEY_ALIAS"))
                .getOrElse("novelarrow")
            keyPassword = providers.environmentVariable("KEY_PASSWORD")
                .orElse(providers.gradleProperty("KEY_PASSWORD"))
                .getOrElse("novelarrow")
            enableV1Signing = true
            enableV2Signing = true
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
        }
        debug {
            signingConfig = signingConfigs.getByName("release")
        }
    }

    // Models and native libraries that tools/prepare.sh builds; they are not in git.
    sourceSets {
        getByName("main") {
            assets.directories.add("prebuilt/assets")
            jniLibs.directories.add("prebuilt/jniLibs")
        }
    }

    lint {
        checkReleaseBuilds = false
        abortOnError = false
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
        unitTests.isIncludeAndroidResources = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
        // A compressed library makes the download smaller.
        jniLibs.useLegacyPackaging = true
    }
}

kotlin {
    jvmToolchain(17)
}

// An APK without the model or the runtime would install and then fail to speak.
tasks.matching { it.name.startsWith("merge") && it.name.endsWith("Assets") }.configureEach {
    val required = listOf(
        file("prebuilt/assets/model/model.q8.gguf"),
        file("prebuilt/jniLibs/arm64-v8a/libptts_ffi.so"),
    )
    doFirst {
        if (required.any { !it.isFile }) {
            throw GradleException("Run android-app/phonon/tools/prepare.sh first")
        }
    }
}

dependencies {
  val composeBom = platform(libs.androidx.compose.bom)
  implementation(composeBom)
  androidTestImplementation(composeBom)

  implementation(libs.androidx.compose.ui)
  implementation(libs.androidx.compose.material3)
  implementation(libs.androidx.compose.material.icons.extended)
  implementation(libs.androidx.activity.compose)
  implementation(libs.androidx.core.ktx)
  implementation(libs.androidx.lifecycle.runtime.compose)
  implementation(libs.androidx.lifecycle.viewmodel.compose)
  implementation(libs.androidx.media3.common)
  implementation(libs.jump3r)

  // The AAR carries JNA's own native library for Android.
  implementation("net.java.dev.jna:jna:${libs.versions.jna.get()}@aar")

  testImplementation(libs.junit)
  testImplementation(libs.kotlinx.coroutines.test)
  testImplementation(libs.androidx.test.core)
  testImplementation("org.robolectric:robolectric:4.14.1")
  testImplementation("org.json:json:20240303")

  androidTestImplementation(libs.androidx.test.core)
  androidTestImplementation(libs.androidx.test.ext.junit)
  androidTestImplementation(libs.androidx.test.runner)
}
