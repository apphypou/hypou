# Native Explore UI gates

No live account, real listing or backend is required. Common/JVM tests, compilation and device tests are separate gates. The UI fixtures exercise the actual feature views, not the production app shell or distribution channel.

## Android / Compose

The four tests in `src/androidInstrumentedTest/kotlin/app/hypou/explore/ExploreNavigationUiTest.kt` mount the shipping Compose screen in a test-only `ComponentActivity`. They use a 32-row deterministic read port. They assert:

1. Scroll to index 14, move a non-zero pixel amount, measure the next row on screen, open it, open the seller, go back twice, and compare the original row’s top and bottom with a 2 **physical pixel** tolerance. No post-return scroll action is allowed.
2. Tapping *Fazer proposta* notifies the host exactly once for the selected (not first) ID and the revalidated price.
3. A guest receives sign-in for the same listing, without a privileged read or offer callback.
4. A sold listing displays “Anúncio indisponível” and never invokes the offer callback.

Integration-owned Gradle setup: `androidInstrumentedTest` dependencies: Compose BOM, `androidx.compose.ui:ui-test-junit4`, `androidx.test.ext:junit`, `androidx.test:runner`; `debugImplementation`: BOM + `androidx.compose.ui:ui-test-manifest`; `testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"`. No test host in production.

From an integrated `native-kmp` checkout:

```sh
./gradlew :feature-explore:compileDebugAndroidTestKotlinAndroid
# Start/attach an Android device, e.g. portrait 393dp wide; verify adb devices first:
./gradlew :feature-explore:connectedDebugAndroidTest \
  -Pandroid.testInstrumentationRunnerArguments.class=app.hypou.explore.ExploreNavigationUiTest
```

Retain instrumentation XML with device, density, API level and tested Git SHA. Do not turn a compiled APK or test class into a device PASS. Run in portrait; repeat in landscape and with increased font scale. The geometry comparison deliberately fails if the target is not actually on screen. The fake market callback proves the feature’s payload, not the integrated proposal screen: test that separately with A1/A4.

## iOS / XCUITest (Mac)

1. Generate/link the `HypouShared` framework to the SwiftUI host and ensure the app scheme builds for Simulator. For isolated tests use a **separate Debug QA bundle**. Add `qa/apple/ExploreNavigationUITests.swift` only to its UI test target and set the app-under-test.
2. In that QA host’s composition, recognize `--qa-explore-long-feed` **only under `#if DEBUG`**, and mount `ExploreScreen(fixturePageSize: 30)`. This initializer uses 15 deterministic listings, no credentials, no HTTP transport and no saved filters; release code never includes this entry. It does not originate from a URL or an app server.
3. List the actual schemes and runtimes; use the installed test device identifier rather than guessing its marketing name.

```sh
xcodebuild -list -project "$QA_TEST_PROJECT"
xcrun simctl list devices available
xcodebuild test -project "$QA_TEST_PROJECT" -scheme "$QA_TEST_SCHEME" \
  -destination "platform=iOS Simulator,id=$SIMULATOR_UDID" \
  -only-testing:"$UI_TEST_TARGET/ExploreNavigationUITests/testDeepFeedSellerBackPreservesSelectedRowAndWindowCoordinate" \
  -resultBundlePath "$PWD/ExploreNavigation.xcresult"
```

The UI test requires the deep row to start off screen; it drags there, measures its window coordinates, opens that ad’s seller, returns twice and requires the same row to reappear within 2 **points** without a swipe. Failure to launch the fixture is a failed gate, not a skipped test. Archive the result bundle and a screenshot. Run on an iOS 15-compatible simulator/device and a current iOS runtime before calling the fallback validated. Test a large Dynamic Type setting separately.

**iOS 15 API audit:** no `.scrollPosition`, `.scrollTargetLayout`, or `NavigationStack` is required. `ScrollViewReader`, named coordinate space, `GeometryReader` preference keys, and two stable IDs (row then intra-row anchor) are used. Feed/detail stay mounted beneath deeper surfaces. An unchanged fractional position is not reset; when identity disappears, the shared reducer chooses a surviving neighbour from the old order. Static API review and Swift syntax parsing do not type-check a Kotlin/Native framework or establish runtime restoration.

## Video parity and limits

The baseline (`src/components/SwipeCard.tsx`) appends the **first video** after photos, uses its thumbnail or last photo as poster, and plays the selected video muted, looped and inline. The read adapter now requests `item_videos(video_url,thumbnail_url)`. Only configured HTTPS media origins are accepted, including for posters. Detail offers **Reproduzir vídeo** and starts only after an explicit tap (deliberate mobile bandwidth difference), using native AVPlayer/VideoPlayer on iOS or VideoView on Android; no WebView. The overlay/route leaving or focus loss stops playback. No clip is requested by scrolling the feed. The previous clip is not retained across identities.

Portable tests cover first-vs-second selection, poster fallback, empty lists, non-HTTPS and lookalike domains. They do **not** confirm codec support, decode time, CDN redirect behavior, battery, audible mute or native-player lifecycle. Test these with a consented/QA HTTPS fixture, slow network and background/foreground transitions before release; never use production tokens or private listing media for this gate.
