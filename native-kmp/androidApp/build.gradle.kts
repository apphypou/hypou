plugins { alias(libs.plugins.android.application); alias(libs.plugins.kotlin.android); alias(libs.plugins.compose.compiler) }
fun configString(value:String)=buildString {
    append('"')
    for(c in value) when(c) {
        '"' -> append("\\\"")
        '\\' -> append("\\\\")
        else -> { require(!c.isISOControl()); append(c) }
    }
    append('"')
}
android {
    namespace = "app.hypou.nativepreview"
    compileSdk = 35
    defaultConfig { applicationId = "app.hypou.nativepreview"; minSdk = 24; targetSdk = 35; versionCode = 1; versionName = "0.1-dev"
        buildConfigField("boolean","HYPOU_STAGING_ENABLED", (providers.gradleProperty("hypou.enableStaging").orNull=="true").toString())
        buildConfigField("String","HYPOU_STAGING_HOST",configString(providers.gradleProperty("hypou.stagingHost").orNull.orEmpty()))
        buildConfigField("String","HYPOU_STAGING_KEY",configString(providers.gradleProperty("hypou.stagingPublicKey").orNull.orEmpty()))
        // All provider integration is an explicit debug + staging opt-in. No provider config is embedded by default.
        buildConfigField("boolean","HYPOU_ANDROID_GOOGLE_ENABLED",(providers.gradleProperty("hypou.androidGoogleEnabled").orNull=="true").toString())
        buildConfigField("String","HYPOU_ANDROID_GOOGLE_WEB_CLIENT_ID",configString(providers.gradleProperty("hypou.androidGoogleWebClientId").orNull.orEmpty()))
        buildConfigField("boolean","HYPOU_ANDROID_LISTING_VIDEO_STATUS",(providers.gradleProperty("hypou.androidListingVideoStatus").orNull=="true").toString())
        buildConfigField("boolean","HYPOU_ANDROID_PREVIEW_LINKS",(providers.gradleProperty("hypou.androidPreviewLinks").orNull=="true").toString())
        // Optional foreground staging audio; SDK and operator flags are independently required.
        buildConfigField("boolean","HYPOU_ANDROID_VOICE_SDK",(providers.gradleProperty("hypou.enableVoiceSdk").orNull=="true").toString())
        buildConfigField("boolean","HYPOU_ANDROID_VOICE_ENABLED",(providers.gradleProperty("hypou.androidVoiceEnabled").orNull=="true").toString())
        buildConfigField("String","HYPOU_ANDROID_LIVEKIT_HOST",configString(providers.gradleProperty("hypou.androidLiveKitHost").orNull.orEmpty()))
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    buildFeatures { compose = true; buildConfig = true }
}
kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }
dependencies {
    implementation(project(":shared"))
    implementation(project(":bridge"))
    implementation("com.squareup.okhttp3:okhttp:4.12.0")
    implementation(libs.coroutines)
    implementation(libs.json) // Existing pinned KMP JSON parser for scoped call hints.
    listOf(":feature-account",":feature-explore",":feature-market",":feature-comms").forEach { implementation(project(it)) }
    implementation(platform(libs.compose.bom))
    implementation(libs.compose.material)
    implementation(libs.compose.foundation)
    implementation(libs.activity.compose)
}

android { defaultConfig { testInstrumentationRunner="androidx.test.runner.AndroidJUnitRunner" } }
dependencies {
    androidTestImplementation(platform(libs.compose.bom))
    androidTestImplementation(libs.ktor.mock)
    androidTestImplementation("androidx.compose.ui:ui-test-junit4")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test:core-ktx:1.6.1")
    debugImplementation(platform(libs.compose.bom))
    debugImplementation("androidx.compose.ui:ui-test-manifest")
}
