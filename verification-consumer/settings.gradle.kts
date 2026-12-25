import org.gradle.api.initialization.resolve.RepositoriesMode

pluginManagement {
    repositories {
        maven { url = uri("https://maven.eazytec-cloud.com/nexus/repository/maven-public/"); content { includeVersionByRegex(".*", ".*", ".*-1\\.0\\.0") } }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        google()
        mavenCentral()
        gradlePluginPortal()
        maven { url = uri("https://mirrors.tencent.com/nexus/repository/maven-public/") }
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {

        exclusiveContent {
            forRepository { maven { url = uri("../build/maven") } }
            filter { includeGroup("com.github.gycrosskit.in-app-message") }
        }
        exclusiveContent {
            forRepository { maven { url = uri(providers.gradleProperty("uiComponentsMavenRepo").orElse("https://jitpack.io").get()) } }
            filter { includeGroup("com.github.gycrosskit.ui-components") }
        }

        exclusiveContent {
            forRepository { maven { url = uri("https://mirrors.tencent.com/nexus/repository/maven-tencent/") } }
            filter { includeGroup("com.tencent.kuikly-open") }
        }

        maven { url = uri("https://maven.eazytec-cloud.com/nexus/repository/maven-public/"); content { includeVersionByRegex(".*", ".*", ".*-1\\.0\\.0") } }
        maven { url = uri("https://maven.aliyun.com/repository/google") }
        maven { url = uri("https://maven.aliyun.com/repository/public") }
        google()
        mavenCentral()
        maven { url = uri("https://mirrors.tencent.com/nexus/repository/maven-public/") }
        maven { url = uri("https://mirrors.tencent.com/repository/maven/thirdparty/") }
        maven { url = uri("https://mirrors.tencent.com/nexus/repository/maven-tencent/") }
    }
}

rootProject.name = "in-app-message-consumer"
