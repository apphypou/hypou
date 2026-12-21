pluginManagement { repositories { gradlePluginPortal(); google(); mavenCentral() } }
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { mavenCentral(); google() }
}
rootProject.name = "HypouNativeKMP"
val jvmOnly = providers.gradleProperty("jvmOnly").orNull == "true"
include(":shared", ":feature-account", ":feature-explore", ":feature-market", ":feature-comms")
if (jvmOnly) {
    rootProject.buildFileName = "build.jvm.gradle.kts"
    rootProject.children.forEach { it.buildFileName = "build.jvm.gradle.kts" }
} else {
    include(":bridge", ":androidApp")
}
