// ★ 宿主 Application 工程（flutter build aar 的 host app，AureMedia 才是真正宿主）
plugins {
    id("com.android.application")
    id("kotlin-android")
}

android {
    namespace = "com.auremedia.music.host"
    compileSdk = 35
    ndkVersion = "27.0.12077973"

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    defaultConfig {
        applicationId = "com.auremedia.music.host"
        minSdk = 21
        targetSdk = 35
        versionCode = 1
        versionName = "1.0"
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            isShrinkResources = false
        }
    }
}

dependencies {
    implementation(project(":flutter"))
}
