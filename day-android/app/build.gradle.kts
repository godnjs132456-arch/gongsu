plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val runNo = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "io.github.mimi.day"
    compileSdk = 35
    defaultConfig {
        applicationId = "io.github.mimi.day"
        minSdk = 31          // 안드로이드 12+ : 위젯 안 체크박스
        targetSdk = 34
        versionCode = runNo
        versionName = "1.$runNo"
    }
    signingConfigs {
        create("fixed") {   // 항상 같은 서명 → 새 버전을 지우지 않고 덮어 설치 가능
            storeFile = file("day.keystore")
            storePassword = "android"
            keyAlias = "day"
            keyPassword = "android"
        }
    }
    buildTypes {
        getByName("release") {
            isMinifyEnabled = false
            signingConfig = signingConfigs.getByName("fixed")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
}

dependencies {
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.work:work-runtime-ktx:2.9.1")
}
