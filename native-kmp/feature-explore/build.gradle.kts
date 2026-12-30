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
            implementation(libs.coroutines)
            implementation(libs.json)
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation(libs.coroutines.test)
            
        }
        androidMain.dependencies {
            implementation("com.squareup.okhttp3:okhttp:4.12.0")
            implementation(project.dependencies.platform(libs.compose.bom))
            implementation(libs.compose.material)
            implementation(libs.compose.foundation)
            implementation(libs.activity.compose)
        }
    }
}
android {
    namespace = "app.hypou.explore.kmp"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
    testOptions { targetSdk = 35 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
}

android { defaultConfig { testInstrumentationRunner="androidx.test.runner.AndroidJUnitRunner" } }
kotlin.sourceSets.getByName("androidInstrumentedTest").dependencies {
    implementation(project.dependencies.platform(libs.compose.bom))
    implementation("androidx.compose.ui:ui-test-junit4")
    implementation("androidx.test.ext:junit:1.2.1")
    implementation("androidx.test:runner:1.6.2")
}
dependencies {
    add("debugImplementation",platform(libs.compose.bom))
    add("debugImplementation","androidx.compose.ui:ui-test-manifest")
}
