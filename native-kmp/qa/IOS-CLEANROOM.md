# iOS: local acceptance gates (no hosted CI)

## 1. Work offline with five small SwiftUI programs
This is a **manual, open-source, Linux clean-room presentation check**. It does not install dependencies, use GitHub Actions, call external APIs, or construct a fake HypouShared framework. Its five projects use independently pinned app sources and local wrapper state, not a single integrated build. The Explore fixture shares the listing label, not its KMP controller; back navigation here is not proof about production state restoration. Native-looking is not equivalent to Apple SwiftUI on a device.

- Linux x86_64; Python 3 and Git.
- Use the [official isim 0.36.0 release](https://github.com/kolabs-dev/isim/releases/tag/v0.36.0) with archive SHA-256 `d8c53a24daa9eddbad0bc8e51efe93d3854c9f2d868f3d7f452102aa34746520`. Use **exact** Swift.org **6.2.4** for its binary Swift modules (release signing fingerprint `52BB 7E3D E28A 71BE 22EC 05FF EF80 A866 B47A 981F`). Use upstream LLVM clang, ld64.lld and llvm-nm; the Linux validation used signed [Debian LLVM packages](https://apt.llvm.org/) version 22.1.8. The bundled Swift linker is not interchangeable. This workflow uses no proprietary Apple SDK.
- Verify `isim version`, `isim toolchain status`, `clang --version`, `ld64.lld --version`, `llvm-nm --version`. For a custom installation prepend upstream LLVM's bin directory to PATH, set CLANG to its clang, then add the isim and Swift directories. ISIM_SWIFT_TOOLCHAIN points to the directory containing the official bin/swift-frontend (or its parent).
- Use a fresh output directory and an existing local Git checkout with all five commits reachable. Run from the repository root:
  ```sh
  python3 native-kmp/qa/verify_ios_pilots.py --repo . --out /tmp/hypou-ios-pilots-new
  ```
  An alternative `--snapshot DIR` accepts a prepopulated directory arranged by exact commit and repository path. The runner checks every input's Git blob hash either way. Branch names, secrets, network access, Apple IDs, signing certificates, and live service credentials are not inputs. No wiping other directories: existing nonempty output fails closed.
- Five lanes verify semantic UI transitions for Welcome, Account, Explore, Market and Comms. Every checked state saves a .txt tree and an unmodified .png. Expect 5 named PASS lines and a final PASS.json, not simply a compiler exit code. A missing UI label, wrong screenshot dimensions, stale login state or lost deep list position must fail. Fixtures use a fresh device-data directory for each lane. Blank/forgotten tests do not count.
- For the broader Account matrix use `native-kmp/iosApp/Features/Account/fixtures/test-forms-isim.py` from `43900994bd3477e9bb6808a9066e857a2da33363`. For a native-style Comms fixture UI-test run use `WITH_UI_TESTS=1 bash native-kmp/feature-comms/qa/ios-preview/build-fixture.sh /tmp/new-comms-qa` at `1f6957ecb3aa7fa6c9814109a97e06956c26406c`. Those project-specific scripts also have no external service requirement. Results are compatibility evidence, not physical microphone, OAuth, push or calls.

## 2. What xtool can actually do
[xtool](https://github.com/xtool-org/xtool) creates and builds a **SwiftPM** iOS application and can install app packages. Its [documented Linux setup](https://xtool.sh/documentation/xtool/installation-linux/) requires an Apple Xcode.xip and extracts Apple's SDK. That is not a clean-room Linux path. Nor does xtool produce Kotlin/Native's Apple framework from our Gradle bridge. [JetBrains host/target support](https://kotlinlang.org/docs/native-target-support.html#host-support) explicitly distinguishes libraries/metadata from final Apple binaries; Linux cannot produce the latter. A prebuilt framework can be useful for a purpose-built consuming project, but it cannot prove parity with the in-flight Kotlin source. We have not run xtool with Apple's SDK on non-Apple hardware, nor claimed a genuine iOS app from a Linux parse or compatibility build.

## 3. Required Apple gate on an available owner-authorized Mac
1. Use the same immutable integrated candidate, including the intended Swift sources in the real app target, compatible local Xcode and the actual Apple simulator runtime. Check Xcode/Swift/Java/Gradle versions and available iPhone UDID. Use a locally supported Xcode for project Kotlin 2.2.20 (its documented compatibility is distinct from xtool's latest instructions). Do not accept agreements or run distribution on the owner's behalf as part of this check.
2. From `native-kmp` on Apple Silicon, run `./gradlew --no-daemon :bridge:linkDebugFrameworkIosSimulatorArm64`. Verify the output is a real arm64-simulator HypouShared.framework with the expected generated interfaces. Stale frameworks, dummy Kotlin symbols, a Swift parse, or an unrelated build do not satisfy this gate.
3. With an available Xcode simulator device, use:
   ```sh
   xcrun simctl list devices available
   xcodebuild -project iosApp/HypouKMP.xcodeproj -scheme HypouKMP -configuration Debug \
     -destination "platform=iOS Simulator,id=$UDID" -derivedDataPath "$TMPDIR/HypouBuild" \
     CODE_SIGNING_ALLOWED=NO build
   ```
   Run the candidate's wired HypouHostUITests with `test -only-testing:HypouHostUITests -resultBundlePath "$TMPDIR/HypouSmoke.xcresult"`. Confirm **at least one** executed case and meaningful transitions, plus screenshots and a clean exit. Build success alone is insufficient. Do not use release signing, deploys, real credentials or production APIs.
4. On authorized real hardware/staging, separately test cold links, Keychain account switching, camera/mic permissions (both accept and deny), callbacks/auth, foreground/background, media, push, two-device calls, Dynamic Type, VoiceOver and Reduce Transparency. A pass in each earlier gate proves nothing by itself about these.

No public distribution, production writes or Android-specific build is part of this checklist.
