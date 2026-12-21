plugins { alias(libs.plugins.kmp); alias(libs.plugins.android.library) }
val products = listOf(":shared", ":feature-account", ":feature-explore", ":feature-market", ":feature-comms")
kotlin {
    jvm { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    androidTarget { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach { target ->
        target.binaries.framework { baseName="HypouShared"; isStatic=true; products.forEach { export(project(it)) } }
    }
    sourceSets {
        commonMain.dependencies { products.forEach { api(project(it)) }; implementation(libs.coroutines); implementation(libs.json) }
        androidMain.dependencies { implementation(libs.ktor.okhttp) }
        iosMain.dependencies { implementation(libs.ktor.darwin) }
        commonTest.dependencies { implementation(kotlin("test")); implementation(libs.coroutines.test) }
    }
}
android {
    namespace = "app.hypou.bridge.kmp"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
    compileOptions { sourceCompatibility=JavaVersion.VERSION_17; targetCompatibility=JavaVersion.VERSION_17 }
}
