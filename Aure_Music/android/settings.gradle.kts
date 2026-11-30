pluginManagement {
    val properties = java.util.Properties()
    file("local.properties").inputStream().use { properties.load(it) }
    val flutterSdkPath = properties.getProperty("flutter.sdk")
    require(flutterSdkPath != null) { "flutter.sdk not set in local.properties" }

    includeBuild("$flutterSdkPath/packages/flutter_tools/gradle")
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}

plugins {
    id("dev.flutter.flutter-plugin-loader") version "1.0.0"
    id("com.android.application") version "8.11.1" apply false
    id("com.android.library") version "8.11.1" apply false
    id("org.jetbrains.kotlin.android") version "2.2.20" apply false
}

include(":app")
include(":flutter")

// ★ cronet_http 等 Flutter 插件子项目：build.gradle 用 kotlin{} 但自身不 apply kotlin-android。
//   Flutter 的 detectApplyingKotlin 遍历 subprojects 时这些项目尚未配置（getSubprojectPluginState=null 被跳过），
//   故在项目配置前（beforeProject）对非 :flutter/:app 的插件子项目显式 apply KGP。
//   :flutter 与 :app 各自 build.gradle.kts 已声明，跳过以免提前配置引发 afterEvaluate 冲突。
gradle.beforeProject(org.gradle.api.Action<Project> {
    // 排除 root project（android_generated，无 AGP）与 :flutter/:app（各自已声明 KGP）
    if (parent != null && name != "flutter" && name != "app") {
        try {
            pluginManager.apply("org.jetbrains.kotlin.android")
        } catch (_: Exception) {
            // 某些项目无 Kotlin 需求，忽略
        }
    }
})

rootProject.name = "android_generated"
