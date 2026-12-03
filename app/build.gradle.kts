import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// ---------------------------------------------------------------------------
// 版本号来源：version.properties
// ★ 每次发版只改这里，versionCode 必须严格递增，否则覆盖安装会失败。
// ---------------------------------------------------------------------------
val versionProps = Properties().apply {
    val file = rootProject.file("version.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val appVersionCode = versionProps.getProperty("APP_VERSION_CODE", "1").toInt()
val appVersionName = versionProps.getProperty("APP_VERSION_NAME", "1.0.0")

// ---------------------------------------------------------------------------
// 发布签名：从 keystore.properties 读取（不入库）。
// ★ 同一个 applicationId + 同一把签名 = 可以覆盖安装并保留数据。
//   换签名、丢 jks、改 applicationId，都会让老用户升不上去。
// ---------------------------------------------------------------------------
val keystorePropsFile = rootProject.file("keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) keystorePropsFile.inputStream().use { load(it) }
}
val storeFileProperty = keystoreProps.getProperty("storeFile")
val hasReleaseSigning = !storeFileProperty.isNullOrBlank() &&
    rootProject.file(storeFileProperty).exists()

android {
    namespace = "com.buffer.timemanager"
    compileSdk = 35
    // Pin the build-tools we actually installed (35.0.0). Without this, AGP 8.7
    // defaults to 34.0.0 and tries to download it through sdkmanager, which
    // cannot accept licences in this workspace-confined environment.
    buildToolsVersion = "35.0.0"

    defaultConfig {
        applicationId = "com.buffer.timemanager"
        minSdk = 26
        targetSdk = 35
        versionCode = appVersionCode
        versionName = appVersionName
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        vectorDrawables { useSupportLibrary = true }
        buildConfigField("String", "APP_VERSION_NAME", "\"$appVersionName\"")
        // HQ（液态玻璃版）身份：与标准版共用 applicationId 与 versionCode 47，
        // 只在包内行为上区分，保证两个版本可以互相覆盖安装。
        buildConfigField("boolean", "IS_HQ", "true")
        // 升级清单地址。发布仓库改公开、或换成自有域名/CDN 时，只改这一处；
        // debug 包与正式包共用同一份清单，靠 channel/versionCode 自己区分。
        buildConfigField(
            "String",
            "UPDATE_MANIFEST_URL",
            "\"https://github.com/Chenyuuh/Buffer/releases/latest/download/version.json\"",
        )
    }

    signingConfigs {
        // 固定的调试签名：保证 CI 与本机产出的包可以互相覆盖安装。
        // 这不是密钥泄漏风险点——debug keystore 本身就是公开的通用密钥。
        getByName("debug") {
            storeFile = file("debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
        if (hasReleaseSigning) {
            create("release") {
                storeFile = rootProject.file(storeFileProperty!!)
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            // 显式绑定上面声明的固定 debug 签名，别让 AGP 在 CI 上回落到
            // 自动生成的 ~/.android/debug.keystore。
            signingConfig = signingConfigs.getByName("debug")
            // debug 包用 .debug 后缀，可以和正式版装在同一台手机上对比。
            applicationIdSuffix = ".debug"
            versionNameSuffix = "-debug"
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            if (hasReleaseSigning) {
                signingConfig = signingConfigs.getByName("release")
            }
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    kotlinOptions {
        jvmTarget = "17"
    }

    buildFeatures {
        compose = true
        buildConfig = true
    }

    lint {
        abortOnError = false
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

// Room 导出 schema：schemas/ 必须一起提交，它是迁移的“真值”。
ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.graphics)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.foundation)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)

    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.kotlinx.coroutines.android)

    // v2.0.0 新增依赖
    implementation(libs.androidx.glance.appwidget)
    implementation(libs.androidx.glance.material3)
    implementation(libs.androidx.core.splashscreen)

    debugImplementation(libs.androidx.compose.ui.tooling)

    testImplementation(libs.junit)
    testImplementation(libs.androidx.room.testing)
    androidTestImplementation(libs.androidx.junit)
    androidTestImplementation(libs.androidx.espresso.core)
    androidTestImplementation(libs.androidx.test.core)
    androidTestImplementation(platform(libs.androidx.compose.bom))
}
