pluginManagement {
    repositories {
        if (providers.gradleProperty("iosOnly").orNull == "true") { mavenCentral(); gradlePluginPortal() }
        else { gradlePluginPortal(); google(); mavenCentral() }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories { mavenCentral(); if (providers.gradleProperty("iosOnly").orNull != "true") google() }
}
rootProject.name = "HypouNativeKMP"
val jvmOnly = providers.gradleProperty("jvmOnly").orNull == "true"
val iosOnly = providers.gradleProperty("iosOnly").orNull == "true"
require(!(jvmOnly && iosOnly)) {"Use apenas uma variante do workspace."}
include(":bridge", ":shared", ":feature-account", ":feature-explore", ":feature-market", ":feature-comms")
if (jvmOnly) {
    rootProject.buildFileName = "build.jvm.gradle.kts"
    rootProject.children.forEach { it.buildFileName = "build.jvm.gradle.kts" }
} else if (iosOnly) {
    rootProject.buildFileName = "build.ios.gradle.kts"
    rootProject.children.forEach { it.buildFileName = "build.ios.gradle.kts" }
} else {
    include(":androidApp")
}
