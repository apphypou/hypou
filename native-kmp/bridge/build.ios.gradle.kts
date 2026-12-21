plugins { alias(libs.plugins.kmp) }
val features = listOf(":shared", ":feature-account", ":feature-explore", ":feature-market", ":feature-comms")
kotlin {
    listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach { target ->
        target.binaries.framework {
            baseName = "HypouShared"; isStatic = true
            features.forEach { export(project(it)) }
        }
    }
    sourceSets {
        commonMain.dependencies {
            features.forEach { api(project(it)) }
            implementation(libs.coroutines); implementation(libs.json)
        }
        iosMain.dependencies { implementation(libs.ktor.darwin) }
        commonTest.dependencies { implementation(kotlin("test")); implementation(libs.coroutines.test); implementation(libs.ktor.mock) }
    }
}
