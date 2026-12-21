# Android native Market UI compile gate (feature only)

Production source is unchanged from 372d24795064085a0d1cc2a31519e00f3c197131. This checkpoint adds two isolated Android instrumentation test cases, a synthetic image provider declaration in the TEST manifest, and a repeatable build gate. No app APK, real user files, live service or credentials are needed.

Native proof: Kotlin & Compose compiler 2.2.20 / target JVM17, actual Android API35 android.jar, Material3 and Activity Compose, real A1 Api.kt + KtorApiTransport.kt. All 12 feature files in commonMain and androidMain were compiled, including pickers/UI, file storage, repository, Ktor transport and session. Production and instrumentation bytecode were checked separately. No source stubs or fake Android classes were used in the production compile.

    cd native-kmp/feature-market
    bash qa/compile-market-compose.sh "$ANDROID_HOME/platforms/android-35/android.jar" "$KOTLIN_AND_KTOR_CP" "$COMPOSE_COMPILER_2_2_20" "$ANDROIDX_CLASSES_CP" "$A1_SHARED_SRC" "$ANDROID_TEST_CP"

For normal Gradle integration configure feature-market **androidInstrumentedTest** with Compose BOM, androidx.compose.ui:ui-test-junit4, androidx.test.ext:junit:1.2.1 and androidx.test:runner:1.6.2. Set testInstrumentationRunner to androidx.test.runner.AndroidJUnitRunner; add debugImplementation of Compose BOM and androidx.compose.ui:ui-test-manifest. Production dependencies are unchanged. The integration owner maintains build.gradle.kts.

    cd native-kmp
    gradle --offline --no-daemon --no-build-cache --max-workers=2 -Pkotlin.compiler.execution.strategy=in-process :feature-market:compileDebugAndroidTestKotlinAndroid

Observed Gradle 8.11.1 + AGP 8.7.3: both :feature-market:compileDebugKotlinAndroid and :feature-market:compileDebugAndroidTestKotlinAndroid executed; BUILD SUCCESSFUL in 2m 3s, 34/34 tasks executed. Log SHA-256: 08e203031b29f6e012a40df46d2a4a1193130160d7a16e49fa4df54e686e8234.

The isolated Gradle fixture uses A1’s unmodified shared production source + build scripts and only the test dependency setup described above. The merged test manifest resolved its test-only provider authority, exported=false, under app.hypou.market.kmp.test; the production library manifest has no marketqa provider.

## Instrumentation coverage authored (not run on a device)

- Replace the account-scoped Compose tree while a native picker result is outstanding. The control case loads the same real 2×2 fixture PNG through the private test FileProvider and the production content resolver/JPEG encoder; a valid pick under the second account affirms its distinct registration and staging. The delayed return from the old picker must never add a photo to either account. The test intentionally supplies the host's member-keyed composition.
- Review a target identified by its actual seller and UUID. Its name appears without an offer being submitted. The button is disabled until the amount falls in range; typing R$100 does not send, pressing the button records precisely one offer for 10000 centavos. Fixture transport only; actual domain/A1-client paths remain covered by the separate 43-test gate in WAVE5.md.

Run both on an authorized emulator/device with `:feature-market:connectedDebugAndroidTest`. Compilation is not execution. This does not prove navigation in the integrated app, device lifecycle, physical camera/photos, APK packaging, production deployment or iOS runtime.
