# Explore iOS visual gate

Production host: compile `ExplorePresentation.swift` alongside `ExploreScreen.swift` and link HypouShared. The feed consumes the KMP rows; its item, seller, authorization, price and restoration rules stay in KMP. The guest seller guard is unchanged. Only the filter button adopts native glass, with compiler ≥6.2 + iOS 26 + transparency enabled. Other systems use an opaque accessible 44-point control. Cards use opaque system colors, scaling text and a photo-first layout. A missing photo is not a product illustration. Native video in the detail remains explicitly tap-to-play and stops on background/disappearance.

**Reference / limits.** Baseline web `839519f:src/pages/Explorar.tsx` uses a card deck, media and a floating filter. This native scrolling pilot is not an implementation of the full swipe deck, favorite/share, or media parity. The fixture has zero product photos/videos: it cannot certify image fidelity, playback or network delivery.

**Two distinct test hosts (no network).**

1. Real Debug app with HypouShared: route `--qa-explore-long-feed` to `ExploreScreen(fixturePageSize:15)`; leave `HYPOU_UI_TARGET` unset. Run ExploreNavigationUITests in its UI-test bundle.
2. Without the KMP framework: make a separate iOS Debug app target (deployment ≥15) with only `visual-pilot/ExploreVisualPilotApp.swift` and the production `ExplorePresentation.swift`. No other @main, KMP, credentials, backend or packages. Attach the same UI test; set **test runner** environment `HYPOU_UI_TARGET=visual-pilot`. This host shares the listing label, not the production controller, detail screen, authentication, effects or restoration routine. Its immutable text rows reproduce the 15 fixture ids and prices. Results must be labeled **fixture-only**, never app parity.

**Run:** On an enrolled simulator target select Product → Test. The test finds Cômoda (fixture-12) initially off-screen, records its window position, opens its detail and the demonstration seller, returns twice and requires the same position and height within 2 points without a corrective gesture. Test report attachments retain four real screenshots with the target in their names. Repeat on small/large viewport; manually check largest accessible text size, VoiceOver reading order, dark appearance, Reduce Transparency and that action labels remain hittable. Repeat once on iOS 15 fallback and iOS 26+ when runtimes are available.

No app or device screenshot is supplied by this source checkpoint. A compiler/parser pass alone is not an Apple UI or KMP-runtime pass.
