plugins { alias(libs.plugins.android.application); alias(libs.plugins.kotlin.android); alias(libs.plugins.compose.compiler) }
android {
    namespace = "app.hypou.nativepreview"
    compileSdk = 35
    defaultConfig { applicationId = "app.hypou.nativepreview"; minSdk = 24; targetSdk = 35; versionCode = 1; versionName = "0.1-dev" }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(project(":shared"))
    listOf(":feature-account",":feature-explore",":feature-market",":feature-comms").forEach { implementation(project(it)) }
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material)
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
}
