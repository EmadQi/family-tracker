// سجل العائلة: تطبيق أندرويد أصلي (Kotlin و Jetpack Compose)، بدون Capacitor وبدون كود ويب.
pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
    }
}
rootProject.name = "family-tracker"
include(":app")
