pluginManagement {
    // GitHub Actions 会自动设置 CI=true。
    // CI 在境外，访问官方仓库（Google/Maven Central/Plugin Portal）更快；
    // 国内本地开发则优先走阿里云镜像，避免官方仓库被墙或超时。
    val isCi = System.getenv("CI") != null
    val mirrors = listOf(
        "https://maven.aliyun.com/repository/public/",
        "https://maven.aliyun.com/repository/central/",
        "https://maven.aliyun.com/repository/gradle-plugin/",
        "https://maven.aliyun.com/repository/google/",
        "https://maven.aliyun.com/repository/jcenter/"
    )

    repositories {
        if (!isCi) {
            mirrors.forEach { maven(it) }
        }
        google {
            content {
                includeGroupByRegex("com\\.android.*")
                includeGroupByRegex("com\\.google.*")
                includeGroupByRegex("androidx.*")
            }
        }
        mavenCentral()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    val isCi = System.getenv("CI") != null
    val mirrors = listOf(
        "https://maven.aliyun.com/repository/public/",
        "https://maven.aliyun.com/repository/central/",
        "https://maven.aliyun.com/repository/gradle-plugin/",
        "https://maven.aliyun.com/repository/google/",
        "https://maven.aliyun.com/repository/jcenter/"
    )

    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        if (!isCi) {
            mirrors.forEach { maven(it) }
        }
        maven("https://jitpack.io")
        google()
        mavenCentral()
    }
}

rootProject.name = "OneTap"
include(":app")
