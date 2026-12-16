plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

val runNo = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()

android {
    namespace = "io.github.mimi.gongsu"
    compileSdk = 35
    defaultConfig {
        applicationId = "io.github.mimi.gongsu"
        minSdk = 24          // 안드로이드 7.0+ : 오래된 폰도 설치되게
        targetSdk = 34
        versionCode = runNo
        versionName = "0.$runNo-beta"
    }
    signingConfigs {
        create("fixed") {   // 항상 같은 서명 → 새 버전을 덮어 설치해도 기록이 남음
            storeFile = file("gongsu.keystore")
            storePassword = "android"
            keyAlias = "gongsu"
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
    implementation("androidx.webkit:webkit:1.11.0")
}
