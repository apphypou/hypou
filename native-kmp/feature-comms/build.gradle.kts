plugins {
    alias(libs.plugins.kmp)
    alias(libs.plugins.serialization)
    alias(libs.plugins.android.library)
    alias(libs.plugins.compose.compiler)
}
val voiceSdk = providers.gradleProperty("hypou.enableVoiceSdk").orNull == "true"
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
        getByName("androidMain").kotlin.srcDir(if(voiceSdk) "src/voiceAndroid/kotlin" else "src/noVoiceAndroid/kotlin")
        androidMain.dependencies {
            if(voiceSdk)implementation("io.livekit:livekit-android:2.32.0")
            implementation(project.dependencies.platform(libs.compose.bom))
            implementation(libs.compose.material)
            implementation(libs.compose.foundation)
            implementation(libs.activity.compose)
            implementation("com.squareup.okhttp3:okhttp:4.12.0")
        }
    }
}
android {
    namespace = "app.hypou.comms.kmp"
    compileSdk = 35
    defaultConfig { minSdk = 24 }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true }
    if(voiceSdk)sourceSets.getByName("main").manifest.srcFile("src/voiceAndroid/AndroidManifest.xml")
}

android { defaultConfig { testInstrumentationRunner="app.hypou.comms.HypouOwnedCommsTestRunner" } }
kotlin.sourceSets.getByName("androidInstrumentedTest").dependencies {
    implementation(libs.coroutines.test)
    implementation(project.dependencies.platform(libs.compose.bom))
    implementation("androidx.compose.ui:ui-test-junit4")
    implementation("androidx.test.ext:junit:1.2.1")
    implementation("androidx.test:runner:1.6.2")
}
// JVM-only Android variant tests use a real pinned org.json instead of the
// mockable Android platform stub. No production/API/Android instrumented
// test dependency or APK runtime classpath is changed.
kotlin.sourceSets.getByName("androidUnitTest").dependencies {
    implementation("junit:junit:4.13.2")
    implementation("org.json:json:20240303")
}
dependencies {
    add("debugImplementation",platform(libs.compose.bom))
    add("debugImplementation","androidx.compose.ui:ui-test-manifest")
}

// Isolated cross-feature synthetic journey. Test dependencies only; the regular and optional APK graphs are unchanged.
kotlin.sourceSets.getByName("androidUnitTest").dependencies {
    implementation(project(":bridge"))
    implementation(project(":feature-market"))
    implementation(libs.ktor.mock)
    implementation(kotlin("test"))
}
