# Market native compile/lease audit

Base b2436dcf37bd074fcd2843b6ed115de0a5d13bc2, unchanged. This is not a release or an SDK build.

## Reproduced failure and fix

1. A signed-in person opens a picker or an outbox sheet. Keep the callback/repository object, then close its account connection. Invoke the picker completion and read media/outbox from the retained object. In wave4 the callback still wrote the old account's private media, and old local media remained readable through the retained object.
2. Added two offline checks to qa/jvm/MarketA1WireTest.kt before changing implementation: on the exact wave4 code, **42 tests, two failures**. The first unexpected operation succeeded in each test; no network or real user data used.
3. The member repository now refuses local outbox/media access and user-initiated operations after close. Private durable records remain accessible to a *fresh connection for the same account*, not to the dismissed sheet. The iOS picker checks whether the expected owner's lease is still open, both before entering and after acquiring the private-store lock. The injected factory constructor also validates the account before accepting the repository.
4. Added a third offline test for wrong owner, closed lease and zero request dispatches. After changes, qa/jvm-market-wave4.sh reported **43/43** JUnit tests and passed the existing two-JVM disk/restart exercise. The three changed Swift sources were parsed together for arm64-apple-ios15.0. These tests do not demonstrate device UI, keychain, photo library, simulator, or backend coverage.

## Native build recipe (integration owner; no duplicate full build)

Prerequisite: integrate the immutable A1 host incl :shared/:bridge, Swift package 6168ad1 plus this branch's native-ios/Features/Market overlay, and A3 ExploreController at 3acd61d. A1 owns all Gradle manifests. Use Gradle 8.11.1, JDK 17 and Android SDK 35 per project config.

From native-kmp/ on Linux or macOS, compile only the library and run its common JVM tests (gradle is a pinned binary; no wrapper assumed):

    gradle --version
    gradle --no-daemon --max-workers=2 :feature-market:compileDebugKotlinAndroid :feature-market:jvmTest

Separately run the 43-test integration harness with the same pinned JUnit/Ktor classpath as WAVE4, real sources rather than protocol stubs:

    (cd feature-market && bash qa/jvm-market-wave4.sh "$CP" "$A1_SHARED_SRC" "$A3_EXPLORE_SRC/Explore.kt")

On an Apple Silicon Mac with Xcode/iOS Simulator SDK, run these from the actually integrated native-kmp directory, not this isolated feature-only branch:

    gradle --no-daemon :bridge:linkDebugFrameworkIosSimulatorArm64
    xcodebuild -list -project iosApp/HypouKMP.xcodeproj
    xcodebuild -project iosApp/HypouKMP.xcodeproj -scheme HypouKMP -configuration Debug -destination 'generic/platform=iOS Simulator' CODE_SIGNING_ALLOWED=NO build

A green host-only shell does not prove it included the feature. Verify the Xcode build log includes MarketScreen.swift, MarketDeviceSession.swift, MarketDeviceStore.swift, the HypouMarket package and the exported HypouShared framework. Android's actual compile result must name :feature-market:compileDebugKotlinAndroid.

## Exact device QA checklist (test accounts/fixtures only)

- Open an owned listing; select a local photo, close/switch account before a delayed picker callback; no file or pending item should be added to either account. Old outbox sheet cannot read, acknowledge or retry; re-enter original member to resume an existing attempt only on explicit confirmation.
- Open another seller's listing from Explore and choose a mixed offer. Return from creating an item in the sheet. Original listing and expected seller retained; current price reloaded; no submission until pressing **Enviar proposta**. An in-flight submission already accepted by the backend is not retractable on logout; check a receipt before retry.
- Rebuild with real generated Swift bindings; check optional numeric bridge and throws signatures, Darwin file protection and JPEG picker on an actual iOS runtime. Also key the host navigation tree by account/lease generation so transient editors and form text do not survive an account switch. No price/photo/UI demo fallback in member routes.
