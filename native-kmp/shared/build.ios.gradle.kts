plugins { alias(libs.plugins.kmp); alias(libs.plugins.serialization) }
kotlin {
    iosArm64(); iosSimulatorArm64(); iosX64()
    sourceSets {
        commonMain.dependencies { api(libs.ktor.core); implementation(libs.coroutines); implementation(libs.json) }
        iosMain.dependencies { implementation(libs.ktor.darwin) }
        commonTest.dependencies { implementation(kotlin("test")); implementation(libs.coroutines.test); implementation(libs.ktor.mock) }
    }
}
