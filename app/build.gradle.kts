import org.jetbrains.kotlin.compose.compiler.gradle.ComposeFeatureFlag

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

// 版はタグ（v1.2.3）から決める。versionCode は版が上がれば必ず増える。
val version = (System.getenv("VERSION_NAME") ?: "1.0.0").removePrefix("v")
val (major, minor, patch) = version.split(".").map { it.toInt() }
val keystore: String? = System.getenv("KEYSTORE_FILE")

android {
    namespace = "app.nikka"
    compileSdk = 35
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "app.nikka" // 変更しない（変えると上書き更新できない）
        minSdk = 26
        targetSdk = 35
        versionName = version
        versionCode = major * 10000 + minor * 100 + patch
    }

    signingConfigs {
        if (keystore != null) create("release") {
            storeFile = file(keystore)
            storePassword = System.getenv("KEYSTORE_PASSWORD")
            keyAlias = System.getenv("KEY_ALIAS")
            keyPassword = System.getenv("KEY_PASSWORD")
        }
    }

    buildTypes {
        release {
            // 不要なコードを除き、起動と画面の動きを軽くする
            isMinifyEnabled = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
            // CHECK_BUILD は画面の自動確認用。配布には使わない
            signingConfig = signingConfigs.findByName("release")
                ?: signingConfigs.getByName("debug").takeIf { System.getenv("CHECK_BUILD") != null }
        }
    }

    buildFeatures { compose = true }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

// 状態は書き換え可能なオブジェクトなので、親が描き直すとき子も描き直す
composeCompiler {
    featureFlags.add(ComposeFeatureFlag.StrongSkipping.disabled())
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.ui:ui")
    implementation("androidx.activity:activity-compose:1.9.3")
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")
}
