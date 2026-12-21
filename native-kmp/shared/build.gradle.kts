plugins {
    alias(libs.plugins.kmp)
    alias(libs.plugins.serialization)
    alias(libs.plugins.android.library)
    
}
kotlin {
    jvm { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    androidTarget { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    iosArm64(); iosSimulatorArm64(); iosX64()
    sourceSets {
        commonMain.dependencies {
            api(libs.ktor.core)
            implementation(libs.coroutines)
            implementation(libs.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.ktor.mock)
        }
        jvmMain.dependencies { implementation(libs.ktor.cio) }
        iosMain.dependencies { implementation(libs.ktor.darwin) }
        androidMain.dependencies { implementation(libs.ktor.okhttp) }
    }
}
android {
    namespace = "app.hypou.shared.kmp"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    
}
