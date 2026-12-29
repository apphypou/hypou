pluginManagement {
    repositories {
        if (providers.gradleProperty("iosOnly").orNull == "true") { mavenCentral(); gradlePluginPortal() }
        else { gradlePluginPortal(); google(); mavenCentral() }
    }
}
dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        mavenCentral(); if (providers.gradleProperty("iosOnly").orNull != "true") google()
        // SDK's exact AudioSwitch source pin lives only on JitPack. Never expose other modules
        // to this repository, and never resolve it for ordinary preview/iOS/JVM builds.
        if (providers.gradleProperty("hypou.enableVoiceSdk").orNull=="true" &&
            providers.gradleProperty("iosOnly").orNull!="true" && providers.gradleProperty("jvmOnly").orNull!="true") {
            exclusiveContent {
                forRepository { maven("https://jitpack.io") }
                filter { includeVersion("com.github.davidliu","audioswitch","039a35aefab7747c557242fa216c9ea11743b604") }
            }
        }
    }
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
