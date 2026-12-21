# Local iOS evidence / A2 independent verification

No production, signing, Apple account, physical device, hosted CI or Android job was used. Each count is scoped to its own immutable source and runner; do not sum them into product coverage.

| Feature / commit | Actual check | Outcome and boundary |
| --- | --- | --- |
| Account [966f7fd](https://github.com/apphypou/hypou/commit/966f7fd3d73205277315af7237cfe320ee15dd69) | Kotlin 2.2.20 + JUnit 4.13.2; Swift 6.2.4 + isim 0.36.0, iPhone 15 local | **60/60** shared account tests; **40/40** native SwiftUI form states in 15 offline screen configurations. A separately timed native resend showed 60s initially and reverted to enabled copy after 61 real seconds. Signup test-domain policy runs before transport. Includes cold restored callback verifier, single use, scoped profile retry. No backend login or real email. |
| Keychain [654f818](https://github.com/apphypou/hypou/commit/654f818d594c3d5bf17bcfe36dbcb45c483315d6) | Actual Swift production vault class linked to open-source simulator Security API; two fresh fixture namespaces, separate launches | **13/13** assertions; three cold starts write → read/remove → confirm absent; repeated independently by A1. No Apple Keychain lock-state, entitlements or Objective-C/KMP linkage is claimed. |
| Chat [e076287](https://github.com/apphypou/hypou/commit/e07628763f728ecba28cb5564d25f7a79301e273) | A2 re-fetched source, compiled Swift XCTest and K2 JUnit separately; parent 1f6957ecb3aa7fa6c9814109a97e06956c26406c counterexample on generated fixture data | **5/5** isolated Swift tests; **13/13** shared chat tests. Parent lost next draft under late HTTP receipt, kept a private row on authorization denial and admitted stale media UI after navigating away/back. Previous-policy probe validated exact Git blobs. No live messages, SDK or network. |
| Ingress [7b245cc](https://github.com/apphypou/hypou/commit/7b245ccd041e511a73681884d88e1ae3ed416296) | Refetched 17 immutable blobs, recomputed Git object IDs, isolated Swift/Linux test package and two separate isim device roots (iPhone 17 preset, OS 26) | **14/14** Swift XCTests; foreground plus warm background scenarios passed. A push fixture before permission left the UI unchanged; wrong scope ignored; allowed ringing hint displayed inspect-only without answering; wrong direct link ignored; valid synthetic link opened; background synthetic banner routed only after explicit tap. Positive/negative view dumps, scripts and exit codes independently observed. No real APNs delivery, Apple Universal Links install, or cold authenticated shipping-host proof. |

The regular typed accessibility XCUITest of Account from the profile wave is **not green** on isim. The compatible runtime view tree exposed the real SwiftUI fields and controls and the scripted touches passed, but its XCUITest accessibility snapshot represented Form rows as generic buttons without child identifiers. Keep Apple Simulator/VoiceOver, the real KMP framework link, signed entitlement checks, actual sandbox auth, and real device release gates open. Local screenshot paths are deliberately not a dependency of this report.

## Reproduce
- Account: feature checkout at the row's SHA. Run `native-kmp/iosApp/Features/Account/fixtures/test-forms-isim.py` against installed isim/Swift/LLVM. The driver requires real visible labels and previous/next control-state checks; it never submits a real request.
- Vault: `bash native-kmp/iosApp/Features/Account/fixtures/verify-vault-isim.sh` at 654f818. No files from the simulated vault belong in evidence uploads.
- Chat: `native-kmp/feature-comms/qa/ios-preview/previous-policy/probe.py` at e076287 verifies historical blob IDs and isolates the old predicates, plus its matching Probe.kt. Independent XCTest uses real ChatInteractionGuard.swift/CallMediaPort.swift and their tests. JVM uses CommsSession, CommsGateway, ChatMedia, and CommsTest.
- Ingress: from 7b245cc, run `bash native-kmp/feature-comms/qa/ios-ingress/verify.sh /fresh/local/output` on a local isim installation. Builds an isolated fixture with actual ChatIngress.swift, synthetic authority and local notification data. The Swift test compilation used Swift language mode 5 with the official Swift 6.2.4 compiler; the actual REST behavior tests use intercepted synthetic responses.

### Independent ingress source manifest
```
7c9a2f391cb5657275a5a46ed1e706cc4f2bcf0e  native-ios/Features/Comms/Sources/HypouComms/CallMediaPort.swift
603206fd6c041f42b972fb1a725b26f017ce0cd4  native-ios/Features/Comms/Sources/HypouComms/ChatIngress.swift
d8712a241ebfdf9476a57bbf6018edde2a83c27a  native-ios/Features/Comms/Sources/HypouComms/ChatIngressREST.swift
cc653fda077b60771eeab8ad4faf56032e8d8b22  native-ios/Features/Comms/Sources/HypouComms/ChatInteractionGuard.swift
4a33605295d58a1da3bce1c09d00796b372d869a  native-ios/Features/Comms/Sources/HypouComms/Contracts.swift
e4200d3fe8526c502d41aec589edbd88b65f2e59  native-ios/Features/Comms/Sources/HypouComms/Realtime.swift
3bb9b9c03b5920dbf41abe1b1af1ab1ed2d7c186  native-ios/Features/Comms/Sources/HypouComms/RealtimePolicy.swift
b3d103043c60b35c2c0611d7a68b1d820639aa0c  native-ios/Features/Comms/Sources/HypouComms/SupabaseChatService.swift
b2284c88cf5c5e788581a2a07dd26069d6de3564  native-ios/Features/Comms/Tests/HypouCommsTests/ChatIngressTests.swift
741734e36f4df47ba26c56d435950bc03f41bd4c  native-ios/Features/Comms/Tests/HypouCommsTests/IOSChatInteractionTests.swift
bdc33121aa5e4d2f2f50d86d914db13a7edf6eb1  native-ios/Features/Comms/Tests/HypouCommsTests/IOSRoomPrivacyTests.swift
d7d4a23f5898c54b05bd680021d70e6769d478ce  native-ios/Features/Comms/Tests/HypouCommsTests/InboxRealtimeTests.swift
47dca2acd86b3d5b74876e8658d58809a832ac7f  native-kmp/feature-comms/qa/ios-ingress/ContentView.swift
67487ccad0eab2c20e2b7c0f1117f6b255997b35  native-kmp/feature-comms/qa/ios-ingress/build.sh
1aeb4d407316b87c96963c5388fec356dba5e185  native-kmp/feature-comms/qa/ios-ingress/verify.sh
a7359f8c79a8a9e5ddfd1faf9a4b8853c0562404  native-kmp/feature-comms/qa/ios-ingress/unrelated.apns
f4514209b13b4f7cd5e45de1d78edc558cb78680  native-kmp/feature-comms/qa/ios-ingress/valid.apns
```
