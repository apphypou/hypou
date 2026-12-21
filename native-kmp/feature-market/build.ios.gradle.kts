plugins { alias(libs.plugins.kmp); alias(libs.plugins.serialization) }
kotlin {
    iosArm64(); iosSimulatorArm64(); iosX64()
    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared")); implementation(libs.coroutines); implementation(libs.json)
            
        }
        commonTest.dependencies {
            implementation(kotlin("test")); implementation(libs.coroutines.test)
            
        }
    }
}
