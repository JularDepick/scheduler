plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
}

/* 发布签名取自环境变量, 使不同构建机可通过同一份源码复现签名产物 */
val releaseKeystorePath = System.getenv("SCHEDULER_KEYSTORE_FILE")
val releaseKeystorePassword = System.getenv("SCHEDULER_KEYSTORE_PASSWORD")
val releaseKeyAlias = System.getenv("SCHEDULER_KEY_ALIAS")
val releaseKeyPassword = System.getenv("SCHEDULER_KEY_PASSWORD")
val releaseSigningReady = listOf(
    releaseKeystorePath,
    releaseKeystorePassword,
    releaseKeyAlias,
    releaseKeyPassword,
).all { !it.isNullOrBlank() }

android {
    namespace = "io.github.julardepick.scheduler"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "io.github.julardepick.scheduler"
        minSdk = 26
        targetSdk = 37
        versionCode = 1
        versionName = "0.1.0"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    signingConfigs {
        if (releaseSigningReady) {
            create("release") {
                storeFile = rootProject.file(releaseKeystorePath!!)
                storePassword = releaseKeystorePassword
                keyAlias = releaseKeyAlias
                keyPassword = releaseKeyPassword
            }
        }
    }

    buildTypes {
        release {
            signingConfig = signingConfigs.findByName("release")
            isMinifyEnabled = true
            isShrinkResources = true
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
    buildFeatures {
        compose = true
    }
}

/* 缺少签名变量时明确失败, 避免静默产出无法升级的未签名包 */
val signingReady = releaseSigningReady
tasks.matching { it.name == "assembleRelease" || it.name == "bundleRelease" }.configureEach {
    val ready = signingReady
    doFirst {
        check(ready) {
            "未配置发布签名: 请设置 SCHEDULER_KEYSTORE_FILE、SCHEDULER_KEYSTORE_PASSWORD、" +
                "SCHEDULER_KEY_ALIAS、SCHEDULER_KEY_PASSWORD"
        }
    }
}

dependencies {
    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons.core)
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.kotlinx.serialization.json)
    testImplementation(libs.junit)
    androidTestImplementation(platform(libs.androidx.compose.bom))
    androidTestImplementation(libs.androidx.compose.ui.test.junit4)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.junit)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    debugImplementation(libs.androidx.compose.ui.tooling)
}
