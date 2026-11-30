plugins {
    id("com.android.application") version "8.11.1" apply false
    id("com.android.library") version "8.11.1" apply false
    id("org.jetbrains.kotlin.android") version "2.2.20" apply false
}

allprojects {
    repositories {
        google()
        mavenCentral()
        // ★ fongmi fork media3（AureMedia 本地仓库），bass_player 的 ExoPlayer 后端依赖
        maven { url = uri("../../third_party/maven") }
    }
}

val newBuildDir: Directory =
    rootProject.layout.buildDirectory
        .dir("../../build")
        .get()
rootProject.layout.buildDirectory.value(newBuildDir)

subprojects {
    val newSubprojectBuildDir: Directory = newBuildDir.dir(project.name)
    project.layout.buildDirectory.value(newSubprojectBuildDir)

    // ★ cronet_http 等 Flutter 插件子项目：build.gradle 用 kotlin{} 但自身不 apply kotlin-android。
    //   Flutter 的 detectApplyingKotlin 遍历 subprojects 时这些项目尚未配置（getSubprojectPluginState=null 被跳过），
    //   故此处只对非 :flutter/:app 的插件子项目显式 apply KGP（它们自身无 kotlin 声明）。
    //   :flutter 与 :app 各自 build.gradle.kts 已声明，跳过以免提前 evaluate 引发 afterEvaluate 冲突。
    if (name != "flutter" && name != "app") {
        pluginManager.apply("org.jetbrains.kotlin.android")
    }

    // Auto-inject namespace for plugins that don't have one
    afterEvaluate {
        if (project.hasProperty("android")) {
            val android = project.extensions.getByName("android") as com.android.build.gradle.BaseExtension
            if (android.namespace == null) {
                android.namespace = "com.auremedia.${project.name.replace("-", "_")}"
            }
        }
    }
}

tasks.register<Delete>("clean") {
    delete(rootProject.layout.buildDirectory)
}