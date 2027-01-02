plugins {
    alias(libs.plugins.kmp)
    alias(libs.plugins.serialization)
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
}
kotlin {
    jvm { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    androidTarget { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    iosArm64(); iosSimulatorArm64(); iosX64()
    sourceSets {
        commonMain.dependencies {
            implementation(project(":shared"))
            implementation(libs.ktor.core)
            implementation(libs.coroutines)
            implementation(libs.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            implementation(libs.ktor.mock)
            
        }
        getByName("androidUnitTest").dependencies {
            implementation(kotlin("test")); implementation(libs.coroutines.test); implementation(libs.ktor.mock)
        }
        androidMain.dependencies {
            implementation(project.dependencies.platform(libs.compose.bom))
            implementation(libs.compose.material)
            implementation(libs.compose.foundation)
            implementation(libs.activity.compose)
            implementation("androidx.credentials:credentials:1.5.0")
            implementation("androidx.credentials:credentials-play-services-auth:1.5.0")
            implementation("com.google.android.libraries.identity.googleid:googleid:1.1.1")
        }
    }
}
android {
    namespace = "app.hypou.account.kmp"
    compileSdk = 36
    defaultConfig { minSdk = 24 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    testOptions { targetSdk = 35 }
    buildFeatures { compose = true }
}

android { defaultConfig { testInstrumentationRunner="androidx.test.runner.AndroidJUnitRunner" } }
kotlin.sourceSets.getByName("androidInstrumentedTest").dependencies {
    implementation(project.dependencies.platform(libs.compose.bom))
    implementation("androidx.compose.ui:ui-test-junit4")
    implementation("androidx.test.ext:junit:1.2.1")
    implementation("androidx.test:runner:1.6.2")
    implementation(libs.ktor.mock)
}
dependencies {
    add("debugImplementation",platform(libs.compose.bom))
    add("debugImplementation","androidx.compose.ui:ui-test-manifest")
}
