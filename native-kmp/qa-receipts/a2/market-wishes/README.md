# Independent offline A4 QA: wishlist and ratings

Baseline: `330e1cce5ba24599183e2ec9171e3597c82125a8`; candidate: `a40387b6ec289c933435f8bc7ef086a0ba1191e9`; shared Api.kt: `491c56618cc83ce95ff773be1010b4076c32ec88`. Kotlin/JVM 2.2.20, JUnit 4.13.2, no backend/Actions. All source Git blob hashes recomputed from file bytes.

Compile each arm separately with the corresponding common market production and test sources below, plus both iOS journey Kotlin fixtures, the pinned shared Api.kt, and the identical attached Gate.kt. Dependencies: Kotlin stdlib, kotlin-test-junit, coroutines and serialization as pinned in the 48h project. Run `app.hypou.market.GateKt old` or `... new` against the corresponding compiled classes, then JUnitCore on the candidate's MarketTest, MarketParityTest, MarketRestartTest, MarketTradeDetailTest, MarketIOSFlowTest, MarketIOSJourneyProbe and MarketWishesTest.

| Check | Observed |
| --- | --- |
| Legitimate scoped GET + POST ratings on old adapter | Both throw “Rota de mercado inválida.”; 0 calls reach the local recording transport. |
| Same routes, DTOs, identity and executor on new adapter | Both allowed, 2 requests, both authenticated. No real HTTP. |
| Candidate regression suite | 45/45 passed; includes 500/501 with tied timestamps, owner/version on writes, canceled/unconfirmed action behavior, namespace separation, and listing validation before transport. |

Does not prove real RLS, backend writes, physical device, Swift cross-framework linking or Account → Market UI composition.

| filename | old Git blob | new Git blob |
| --- | --- | --- |
| A1MarketTransport.kt | abdc95fa459d3c97a5e23dfb99386eb32cd98277 | cd4e65fe66bb79d28b0835834d3c3fb0baa61326 |
| Api.kt | df5e14992f28573c154959a4ae7da7ba6b1cc199 | df5e14992f28573c154959a4ae7da7ba6b1cc199 |
| Market.kt | ef1e6b291c2f4683fe752ff438ae1257364b0fde | ef1e6b291c2f4683fe752ff438ae1257364b0fde |
| MarketEdit.kt | 90ef12abfde762481d86fe066dddca5b870f530d | 90ef12abfde762481d86fe066dddca5b870f530d |
| MarketFixture.kt | 292c583427d75b2dd0e5cbe3dde6530c22514591 | 292c583427d75b2dd0e5cbe3dde6530c22514591 |
| MarketIOSFlowTest.kt | 60df72de9c379ca8e6336e439a3bae441fe11abd | 60df72de9c379ca8e6336e439a3bae441fe11abd |
| MarketIOSJourneyFixture.kt | a48848dffc5de3fe902bcafd5f194e9755624b62 | a48848dffc5de3fe902bcafd5f194e9755624b62 |
| MarketIOSJourneyProbe.kt | ebe52eac4b02106bced4af75490afec00be73042 | ebe52eac4b02106bced4af75490afec00be73042 |
| MarketOutbox.kt | 01f20f8a60069b6450e3bb710e2f0f08c3bcec3d | 0e4934e310d5205eaeb0aa9da342822cbf06e55a |
| MarketPages.kt | a17504e5a7f21110a6fd42510ea104e7b0a14784 | a17504e5a7f21110a6fd42510ea104e7b0a14784 |
| MarketParityTest.kt | 0fe7112dfaed5a6222cd80c6895b686c470fcc6b | 0fe7112dfaed5a6222cd80c6895b686c470fcc6b |
| MarketProposal.kt | 3889b4f9cc7a7d976f9b2fc34b03f8904a1a7ecf | 7d862081e0726b34972dba141171f30f0e7016a2 |
| MarketRatings.kt | de73315e003640e258b7eeff05dadc31025758b2 | de73315e003640e258b7eeff05dadc31025758b2 |
| MarketRestartTest.kt | 3ad5e79dc1c5fd82a06704e07e73adad937c7626 | 3ad5e79dc1c5fd82a06704e07e73adad937c7626 |
| MarketTest.kt | aaac3aaa233993ae017e10dde69f53ba2af88850 | aaac3aaa233993ae017e10dde69f53ba2af88850 |
| MarketTradeDetailTest.kt | ae97d101bcd84943842c111c97bb692618f05f55 | ae97d101bcd84943842c111c97bb692618f05f55 |
| MarketTradeDetails.kt | cb03a1e76b762af87a7eb21ad46ef0bb08a5d462 | cb03a1e76b762af87a7eb21ad46ef0bb08a5d462 |
| MarketWishes.kt | absent | 199122f93591539ea3e30601252f44c9074dea81 |
| MarketWishesTest.kt | absent | 677615934be098dd8c61123677716eecc7b5e82c |
| Marketplace.kt | 78bbf090f2166092ab905d418119849e704d6bd6 | 867dbb66b3e05af4d21e7016ced89a095a405c38 |
