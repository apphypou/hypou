# HYPOU native KMP: manual, zero-account QA

**Baseline:** apphypou/hypou `839519f793dbe1bbe12760b76f4c18b2fba9138f`. The tests below establish separate claims. A green Kotlin test does **not** prove an Apple app or an Android app builds or functions. Use generated fixture data; do not reuse developer or production credentials. No paid runners, CI triggers or store submissions.

| Gate | Evidence required | What it does not show |
|---|---|---|
| Inventory | Match 28 product paths (includes wildcard), 13 admin route declarations and dashboard index against baseline sources; see routes.json | Native feature/legacy production build 79 parity |
| Linux logic | `:shared:jvmTest` + each of 4 features' `jvmTest`. Five non-empty current JUnit reports; exact clean SHA | K/N native runtime, Compose or SwiftUI drawing |
| Android | Debug build, emulator/device install, separate instrumentation test with synthetic data | iOS/Apple compatibility, background push delivery to a physical phone |
| Apple | On Mac with licensed SDK: Kotlin Apple framework links to SwiftUI, Xcode debug build and real simulator interaction | App Review, device push, Keychain/sensor/call behavior |
| Devices | Permission denied/granted/revoked, terminated app, session change, media/audio interruption and push on appropriate physical devices with staging fixtures | Authorization to ship or publish |

1. `python3 -m unittest discover -s native-kmp/qa -v`.
2. `python3 native-kmp/qa/check.py --route-only --output /tmp/hypou-routes-01`.
3. In a worktree with A1–A5 integrated, run `python3 native-kmp/qa/check.py --gradle /path/to/gradle --output /tmp/hypou-jvm-01`. Output must be a fresh directory outside Git. Pin Gradle 8.11.1, Kotlin 2.2.20; JDK 21 can target 17. Use a writable `GRADLE_USER_HOME`. The command forces JVM-only mode, rejects empty tests, stale or duplicate XML and checks subprocess exit. Keep report.json and raw logs. If the SHA is null or dirty, do not report a clean commit result. Manual CLI/JUnit runs must be labeled as fallback, not a Gradle build.
4. Compile Android natively on an Android-equipped Linux or Mac host, using the pinned build-tools/SDK named in the checked-in project. Do not automatically accept license agreements. If an existing emulator is available, install only the debug/test app, log build SHA and the device model/API, then rerun acceptance on a real phone.
5. On Apple hardware, open the actual iOS project and use an installed simulator destination (capture `xcodebuild -showdestinations`); link the actual KMP framework and fail closed if missing. Kotlin/Native [target support](https://kotlinlang.org/docs/native-target-support.html) distinguishes intermediate KLIBs from Apple final binaries. Do not treat a syntax parse, Swift host test or compatibility simulator as an Apple build.

## Cross-platform pilot (run the same acceptance on both UIs)

Use a synthetic fixture with multiple pages and at least two items sharing a title. Apply a named filter. Scroll to an item below the first screen; record stable ID and vertical offset relative to the visible list. Open the detail, tap the seller, verify seller ID, go back to the same detail ID, then return to the feed. Without interaction, assert the original filter, selected ID and offset (within 24 pt/dp, same viewport/fonts). A screenshot of the first screen or an item name alone cannot prove restoration. Repeat with expired/unavailable item, loading retry and a background/foreground round trip. Keep accessibility focus and large type separate checks. Mark fixture too short, missing ID or missing SDK **BLOCKED**, not PASS.

High-priority additional contracts: logout/switch-user cache isolation; anonymous vs protected onboarding; denied vs cancelled media result; list reconciliation when partial upload or offer receipt is unknown; avoid resending after app restart; realtime subscription removed on account switch; permission and retry after a call interruption. External provider behavior must be validated on approved staging or device. Distinguish known source contracts from missing production adapters. Do not "verify" via live destructive actions.

## First verified evidence, not whole-app certification

- Independent Linux JVM re-run of Marketplace wave 2: `60a441cc3eab7a84de001daabcce4d21a08dc966`. Thirteen test/script/source blobs were read at the immutable ref and their Git blob hashes checked. Ran `bash native-kmp/feature-market/qa/jvm-market-wave2.sh '/path/to/kotlin-junit-jars/*'`. Kotlin 2.2.20/JUnit 4.13.2/OpenJDK 21: **19/19**; child process halted at the test checkpoint (exit 86), second JVM reloaded disk without automatic network and completed explicit retry. This runs a JVM file adapter against a temporary directory, not Android process death, Keychain or iOS file protection.
- Swift-only stage preserved in separate ref `ios-native/a6-qa` (8 Python self-checks), not the new architecture. Linux Swift 6.2.4 official toolchain verified and a tiny Swift host executable ran. Swift package evidence belongs to each relevant commit; Swift-only code is not treated as cross-platform domain.
