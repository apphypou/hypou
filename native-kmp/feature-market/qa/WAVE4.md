# Marketplace handoff: authenticated Explore → proposal

Baseline apphypou/hypou 839519f793dbe1bbe12760b76f4c18b2fba9138f, marketplace parent d4f42a2a8f8ecd8459f038745693c8162d015a77.

Legacy parity references: src/pages/Explorar.tsx (guest login, pendingLike scoped to proposer and selected seller/item, return from new listing); src/components/SelectItemDialog.tsx (available active inventory, up to three distinct items, quantities, cash and floor-based margin range). Native routes use stable item ID plus seller ID from the Explore callback; prices, availability and owner always come from authenticated Market reads. No selection implies a write. Returning from creating a listing reopens the existing proposal with fresh data. The user must confirm again if the quote changes. Access token and origin come from the member-scoped host connection; closing the lease invalidates that proposal.

Evidence: qa/jvm-market-wave4.sh compiles A1's shared Api.kt and KtorApiTransport.kt at 491c56618cc83ce95ff773be1010b4076c32ec88 and A3's actual Explore.kt at 3acd61d4f6e20f93e72fee9b5f9bc4114946af64 (blob 1a7bca90ed730c89f6a400fa7263408cc2d013c4). The feature does not depend on Explore in the app graph. To reproduce with the pinned JVM classpath from WAVE3.md:

    bash qa/jvm-market-wave4.sh "$CP" "$A1_SHARED_SRC" "$A3_EXPLORE_SRC/Explore.kt"

Observed: 40/40 JUnit tests, including nine handoff tests against in-process Ktor MockEngine with fake identities; second JVM restored interrupted submissions without sending automatically. Tests check stale advertised prices, mixed items/quantity/cash, own item, changed seller, unused/deleted target, stock reservation, delayed session invalidation, unavailable inventory, return after new item, changed price and floor/large centavo arithmetic. No production, staging, or live user mutation.

Swift sources parsed as arm64-apple-ios15.0, not Apple SDK-compiled. Pending host/Xcode/Android runtime validation: linking HypouShared, native UI/picker navigation, correctly implemented member-scoped token invalidation, actual device runs. Before production use, read the selected seller through Explore's callback, route only after login, and use the authenticated repository and private media staging closure, never the fixture constructor. In a race after preflight, transaction enforcement remains the authority.
