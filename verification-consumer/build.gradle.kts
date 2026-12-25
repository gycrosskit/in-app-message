plugins {
    kotlin("multiplatform") version "2.2.21-1.0.0"
    kotlin("plugin.compose") version "2.2.21-1.0.0"
    id("com.android.application") version "8.10.1"
}
val messageVersion = providers.gradleProperty("messageVersion").orElse("0.1.0").get()
val kuiklyRenderFrameworkDir = providers.gradleProperty("kuiklyRenderFrameworkDir").orNull
kotlin {
    androidTarget { compilerOptions.jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_11) }
    iosArm64()
    iosX64 { binaries.framework {
        baseName = "MessageConsumer"
        isStatic = true
        kuiklyRenderFrameworkDir?.let { linkerOpts("-F$it", "-framework", "OpenKuiklyIOSRender") }
    } }
    iosSimulatorArm64 { binaries.framework {
        baseName = "MessageConsumer"
        isStatic = true
        kuiklyRenderFrameworkDir?.let { linkerOpts("-F$it", "-framework", "OpenKuiklyIOSRender") }
    } }
    ohosArm64()
    sourceSets.commonMain.dependencies {
        api("com.github.gycrosskit.in-app-message:in-app-message:$messageVersion")
    }
}
android {
    namespace = "io.github.gycrosskit.inappmessage.consumer"
    compileSdk = 36
    defaultConfig { applicationId = "io.github.gycrosskit.inappmessage.consumer"; minSdk = 24; targetSdk = 36 }
    buildTypes { getByName("release") {
        isMinifyEnabled = true
        proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
    } }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_11; targetCompatibility = JavaVersion.VERSION_11 }
}
tasks.register("verifyIsolation") {
    doLast {
        val resolution = configurations.getByName("debugRuntimeClasspath").incoming.resolutionResult
        check(resolution.allDependencies.none { it is org.gradle.api.artifacts.result.UnresolvedDependencyResult }) { "All dependencies must resolve before checking UI isolation" }
        val deps = resolution.allComponents.mapNotNull { it.moduleVersion }
        val forbidden = deps.filter {
            it.group.startsWith("org.jetbrains.compose.ui") || it.group.startsWith("org.jetbrains.compose.foundation") ||
                it.group.startsWith("org.jetbrains.compose.material") || it.group.startsWith("androidx.compose.ui") ||
                it.group.startsWith("androidx.compose.foundation") || it.group.startsWith("androidx.compose.material")
        }
        check(forbidden.isEmpty()) { "Second CMP UI found: $forbidden" }
        check(deps.any { it.group == "com.tencent.kuikly-open" && it.name.startsWith("compose") })
        val components = deps.filter { it.group == "com.github.gycrosskit.in-app-message" }
        check(components.isNotEmpty() && components.all { it.version == messageVersion }) { "Wrong component version: $components" }
        check(deps.none { it.group.startsWith("cn.jiguang") || it.group == "com.github.gycrosskit.push" })
        println("PASS InAppMessage, Kuikly without Push or a second UI engine")
    }
}
