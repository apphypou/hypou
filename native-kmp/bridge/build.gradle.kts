plugins { alias(libs.plugins.kmp); alias(libs.plugins.android.library) }
val fcmSdk = providers.gradleProperty("hypou.enableFcmSdk").orNull == "true"
val products = listOf(":shared", ":feature-account", ":feature-explore", ":feature-market", ":feature-comms")
kotlin {
    jvm { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    androidTarget { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
    listOf(iosArm64(), iosSimulatorArm64(), iosX64()).forEach { target ->
        target.binaries.framework { baseName="HypouShared"; isStatic=true; products.forEach { export(project(it)) } }
    }
    sourceSets {
        commonMain.dependencies { products.forEach { api(project(it)) }; implementation(libs.coroutines); implementation(libs.json) }
        getByName("androidMain").kotlin.srcDir(if(fcmSdk) "src/fcmAndroid/kotlin" else "src/noFcmAndroid/kotlin")
        androidMain.dependencies {
            implementation(libs.ktor.okhttp); implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.10.2")
            if(fcmSdk) {
                implementation("com.google.firebase:firebase-messaging:26.0.3")
                implementation("com.google.android.gms:play-services-tasks:18.4.1")
                implementation("androidx.core:core:1.13.1")
            }
        }
        getByName("androidUnitTest").dependencies {
            implementation(kotlin("test")); implementation(libs.coroutines.test); implementation("junit:junit:4.13.2"); implementation(libs.ktor.mock)
        }
        iosMain.dependencies { implementation(libs.ktor.darwin) }
        commonTest.dependencies { implementation(kotlin("test")); implementation(libs.coroutines.test); implementation(libs.ktor.mock) }
    }
}
android {
    namespace = "app.hypou.bridge.kmp"
    compileSdk = 35
    if(fcmSdk)sourceSets.getByName("main").manifest.srcFile("src/fcmAndroid/AndroidManifest.xml")
    defaultConfig { minSdk = 24 }
    compileOptions { sourceCompatibility=JavaVersion.VERSION_17; targetCompatibility=JavaVersion.VERSION_17 }
}
