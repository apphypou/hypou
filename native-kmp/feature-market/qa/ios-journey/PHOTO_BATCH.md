# Ordered photo import on iOS (offline evidence)

Legacy reference: `839519f793dbe1bbe12760b76f4c18b2fba9138f`, `src/pages/NovoItem.tsx` (182–250, 288) and `src/pages/EditarItem.tsx` (223, 287). The legacy editor allowed multiple gallery images up to the remaining ten slots. The original Swift picker at `6168ad1` set selectionLimit=1.

The create/edit form now requests ordered multiple selection via PHPicker, bounded by remaining slots. Local JPEG preparations run serially; one rejected image does not discard its successfully prepared neighbors. Each provider has a timeout and the editor can cancel and discard an unfinished import. This changes local selection only; it does not upload photos automatically, waive moderation, or change submission and recovery rules.

## Reproducible offline gates

1. With Swift 6.2.4 on Linux, create a temporary Swift package named HypouMarket (swift-tools-version 5.9) containing only the unmodified `MarketPhotoBatch.swift` in Sources/HypouMarket and `MarketPhotoBatchTests.swift` in Tests/HypouMarketTests; add the standard test target with dependency HypouMarket. Run `swift test`. **7 XCTest, 0 failures**. Covers 8 existing slots + 5 selections, order, mixed invalid inputs, no reads when full, atomic cancellation, early/late cancellation, timeout + late success and duplicate completion. The temporary package does not link the iOS UI.
2. On an open-source isim kit with the Swift 6.2.4 toolchain, invoke `isim swiftc -typecheck Market.swift MarketPhotoBatch.swift MarketPhotoPicker.swift` with the exact Swift package source files. **Passed** without compiler warnings on the clean-room framework definitions. This does not exercise an actual photo provider.
3. Contrast this property in a minimal SwiftUI View: `@State private var creating=false, checkedSeller:String?`. `isim swiftc -typecheck Before.swift` correctly fails with “property wrapper can only apply to a single variable”. Separate those two declarations as in the candidate: the same command succeeds. Related grouped properties are split in MarketScreen, MarketViews, and the fixture host.
4. `swiftc -frontend -parse -target arm64-apple-ios15.0` individually passes on MarketScreen, MarketViews, MarketIOSJourneyHost, MarketPhotoBatch, MarketPhotoPicker. This is **syntax**, not Apple target linking.

## Remaining Apple-device checks

On iPhone: create and edit a draft with zero and eight saved photos; select in a particular order, cancel iCloud retrieval, return to another draft, and confirm no stale results join the new selection. Confirm missing/corrupt images show a notice, retained photos stay in order, and a submission is not made merely by picking photos. Validate VoiceOver focus, memory pressure, actual HEIC decoding, Apple PhotosUI, and authenticated KMP host on Apple runtime. No credentials, network, device photo library, production writes, or Android were used for these gates.
