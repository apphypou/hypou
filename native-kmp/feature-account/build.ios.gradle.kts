plugins { alias(libs.plugins.kmp); alias(libs.plugins.serialization) }
kotlin {
    iosArm64(); iosSimulatorArm64(); iosX64()
    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared")); implementation(libs.coroutines); implementation(libs.json)
            implementation(libs.ktor.core)
        }
        commonTest.dependencies {
            implementation(kotlin("test")); implementation(libs.coroutines.test)
            implementation(libs.ktor.mock)
        }
    }
}
