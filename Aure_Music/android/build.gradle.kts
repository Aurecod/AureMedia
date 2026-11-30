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

    // ★ cronet_http 等 Flutter 插件子项目无 kotlin-android 声明，但 build.gradle 用 kotlin()
    //   detectApplyingKotlin 的 apply 可能失败（KGP alias），此处显式 apply 确保 kotlin() 可用
    try {
        pluginManager.apply("org.jetbrains.kotlin.android")
    } catch (_: Exception) {
        // 某些插件无 Kotlin 需求，忽略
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