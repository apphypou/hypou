# Candidate gates (manual, no services/accounts or production access)

This target is a separate native port, not the Capacitor runtime. The source inventory is pinned to `839519f793dbe1bbe12760b76f4c18b2fba9138f`. It is not evidence of parity with TestFlight 79, whose source is not yet identified.

## Run from the repository root

1. Check the gate logic: `python3 -m unittest discover -s native-ios/QA -v`.
2. Quick route drift: `python3 native-ios/Scripts/check.py --output /tmp/hypou-routes-01 --route-only`.
3. Integrate all five packages in the same worktree. Run `python3 native-ios/Scripts/check.py --output /tmp/hypou-host-01` with Swift in PATH. Use a new output directory each time; JSON and raw logs stay local. A missing package, compiler, timeout, zero executed tests, or failed suite fails the gate. Commit identity is null without a checkout. Do not call results from a dirty or assembled workspace evidence of an immutable commit; rerun the integration SHA after committing. Host Linux compiles pure code, not iOS-guarded views. Routes count declared paths, not functioning features.
4. On permitted Apple hardware, list simulator destinations: `xcodebuild -project native-ios/HypouNative.xcodeproj -scheme HypouNative -showdestinations`. Pick an actual simulator UDID and run `xcodebuild -project native-ios/HypouNative.xcodeproj -scheme HypouNative -destination "platform=iOS Simulator,id=$UDID" -derivedDataPath /tmp/hypou-derived build`. A simulator build is not a passed UI journey. Do not archive, sign for distribution or upload automatically.
5. On an Apple simulator, run the journey below with an injected offline fixture. Retain screenshots, OS, simulator UDID, orientation, accessibility size and exact clean SHA. On a physical iPhone separately validate Apple Sign-In callback, media permissions, push delivery, call audio/route, background/foreground and VoiceOver. Use an approved staging account/fixture, never production data. Distribution is a separate owner decision.

## First vertical slice: feed → detail → seller → return

- Seed deterministic, nonpersonal listing IDs and at least two scroll screens. Record the visible IDs and the position of a scrolling target that is **not** the first item. Tap target. Assert detail belongs to that same ID, not merely matching text.
- Open the advertiser from that detail; check the expected synthetic seller ID. Back once must return to the *same listing detail*. Dismiss; assert the same listing ID remains in the viewport without scrolling or a new search. For scroll precision, record the target's vertical position before/after with the same device, size and Dynamic Type; allow at most 24 pt drift. Repeat after returning from an inactive app.
- Run a second fixture with similarly named items and different IDs; start from a later page; check cancel/back and retry without duplicates. A single result or first-screen-only dataset cannot establish restoration.
- Record 5 separate observations: target ID/offset before, detail ID, seller ID, detail ID after back, returned target ID/offset. Without those, report NOT RUN/BLOCKED; no substituting unit tests, a PNG, an empty XCTest action, or simplified compatibility-simulator rendering.
- Accessibility: Large Text and screen-reader focus return to the same row, plus a no-results network error, retry and offline recovery. Verify 44 pt minimum controls, contrast and labels separately; host tests do not certify them.

## Surfaces

`routes.json` inventories every explicit route in `src/routes/ProductRoutes.tsx` and `src/routes/adminRoutes.tsx`. A web-only acquisition or administration surface is recorded, not silently counted as a native feature. Separate schema/contract checks are still needed for Auth tokens, Realtime subscriptions, Storage upload/cancel/retry and LiveKit. Fixture tests cover only code paths actually executed. Record missing or simulated behavior, never promote it to production parity.

## Optional Linux compatibility simulation

[isim](https://github.com/kolabs-dev/isim) is a reimplementation, not Apple's simulator. Pin the binary, verify its checksum, use an isolated data directory and only bundled fixture identity. Its build prerequisites include upstream LLVM clang/lld >=21 and Swift 6.2.4; the Swift bundle's clang/lld is not sufficient. Apple SDKs and credentials are not required for this compatibility check and must not be downloaded to the Linux host for this project. An isim screenshot is evidence of that compatibility runtime, not an iPhone, Xcode, or App Store gate.
