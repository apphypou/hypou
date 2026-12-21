# Visual fixture receipt – independent iOS-compatible runtime

Only the two Swift inputs from Hypou `ff68aeeaab14e739f23786a4121e904e57b66a8a`: `ExplorePresentation.swift` and `ExploreVisualPilotApp.swift`. Debug, no KMP link, network, account, Photos, native Apple runtime or production app. The listing label is reused production UI; the item/detail/seller routing here is a disconnected fixture. 15 synthetic rows match the KMP fixture’s IDs, names, categories and prices.

**Executed:** isim 0.36.0 Linux, Swift 6.2.4, preset iPhone 17, emulated OS 26. Verified actual layout dumps and screenshots, not just generated source. Display 402×874 pt, PNG 804×1748. Initially offset 0; six wheel gestures of 490 pt and one of 348 pt scroll to 3288 pt. Tapped visible `explore.item.fixture-12`, verified Cômoda / R$ 2.300,00, opened `explore.seller.open`, verified Perfil de demonstração, returned via both Back buttons. No corrective scroll. Restored offset **3288 pt**, before/after PNGs and view dumps are byte-identical. This does not show performance, production KMP navigation, Apple accessibility, or actual listings.

| Capture | PNG SHA-256 |
|---|---|
| [Before](01-feed-before.png) | 313dfb1150d71c43c12cd958caf02577b2d475656005cd186b391ba5703603cc |
| [Detail](02-item.png) | 15612e004418e39d9068595e4f63d422feb6b800f4372dc0fa48efcb9674eb53 |
| [Seller](03-seller.png) | 058736e44ac25f636ccf7d82f06a4ff12849b3ec3c3f63b99bfcf332593f3c96 |
| [Restored](04-feed-restored.png) | 313dfb1150d71c43c12cd958caf02577b2d475656005cd186b391ba5703603cc |

Replay in this fixture: 6 × `scroll 200 440 0 -490 0.45 wheel; wait .30` and 1 × `scroll 200 440 0 -348 0.45 wheel; wait .30`; confirm offset 3288, then `tapid explore.item.fixture-12`, `tapid explore.seller.open`, `tapid explore.back.seller`, `tapid explore.back.detail`, waiting 0.4s and inspecting after each action. View dumps before/after SHA-256 ad6277f12d47fa0a061a745aab4088ffe8716040b4c3c5d3cac6eb86091fdb03. Comparing capture images on a separate run can differ with status-bar time; compare the measured coordinates, not historical wall-clock pixels.
