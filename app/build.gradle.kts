plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

// 版本號：GitHub Actions 會用 KM_VERSION_CODE 帶入 run_number，本機建置預設 1
val kmVersionCode = (System.getenv("KM_VERSION_CODE") ?: "1").toInt()

android {
    namespace = "com.kamaje122.kamaline"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.kamaje122.kamaline"
        minSdk = 29
        targetSdk = 35
        versionCode = kmVersionCode
        versionName = "1.0.$kmVersionCode"
        // 程式內更新（In-app Update）要查詢的 GitHub repo
        buildConfigField("String", "UPDATE_REPO", "\"kamaJe122/KamaLine\"")
    }

    signingConfigs {
        // 固定的簽章金鑰：每次 CI 建置的 APK 簽章相同，程式內更新才能直接覆蓋安裝
        getByName("debug") {
            storeFile = file("km-debug.keystore")
            storePassword = "android"
            keyAlias = "androiddebugkey"
            keyPassword = "android"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("debug")
        }
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("debug")
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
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
    testOptions {
        unitTests.isIncludeAndroidResources = true
        // 測試分兩組同時跑，彼此不共用資料
        unitTests.all { it.maxParallelForks = 2 }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.activity.compose)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.compose.ui)
    implementation(libs.androidx.compose.ui.tooling.preview)
    implementation(libs.androidx.compose.material3)
    implementation(libs.androidx.compose.material.icons)
    debugImplementation(libs.androidx.compose.ui.tooling)

    implementation(libs.zxing.core)
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    testImplementation(platform(libs.androidx.compose.bom))
    testImplementation(libs.androidx.compose.ui.test.junit4)
    debugImplementation(libs.androidx.compose.ui.test.manifest)
    testImplementation(libs.junit)
    testImplementation(libs.robolectric)
    testImplementation(libs.androidx.test.core)
    testImplementation(libs.mockwebserver)
}
