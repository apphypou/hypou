plugins { alias(libs.plugins.kmp) }
val products = listOf(":shared", ":feature-account", ":feature-explore", ":feature-market", ":feature-comms")
kotlin {
    jvm { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    sourceSets {
        commonMain.dependencies { products.forEach { api(project(it)) }; implementation(libs.coroutines); implementation(libs.json) }
        commonTest.dependencies { implementation(kotlin("test")); implementation(libs.coroutines.test); implementation(libs.ktor.mock) }
    }
}
