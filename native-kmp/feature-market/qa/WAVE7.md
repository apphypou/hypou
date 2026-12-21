# Native Market: verify a negotiation before acting

Baseline legacy 839519f793dbe1bbe12760b76f4c18b2fba9138f; previous native f84519ae7df3028671495b6a13018f4ae35b814a. No backend change.

| Original behavior | Native status in this candidate |
|---|---|
| SelectItemDialog.tsx limits offer lines to three distinct owned listings (not three wishlist entries), quantity per line plus optional cash. | Existing MarketOffer/MarketProposals path; unchanged. |
| matches.getMatch reads participants, match_items, quantities, optional cash/payer, confirmation flags and cancellation reason. Old matches without line records use item_a/item_b. | New, explicit read-only detail in signed-in SwiftUI/Compose. The owner is verified before reading any line; each line is bound to the requested match. Shows your/their parts, current catalog unit price, quantities, subtotals, payment direction and recorded confirmations. Cash without a known payer is marked unassigned; an unavailable catalog row is not silently erased. Opening, retrying or closing the detail never calls a mutation. |
| Sender can withdraw a pending proposal; recipient can accept/reject. Either can withdraw an accepted negotiation; each can confirm their own delivery once. Terminal cases have no actions. | Existing domain action table, explicit confirmation prompts and authenticated RPC. Previewing a detail is not confirmation. Backend permissions/stock are authoritative. |
| matchService.ts readProposalOutcome checks cancelled_by == the current actor on ambiguous cancellation; accepted→completed is valid, confirmation must match actor side. | Fixed cancellation readback: exact match, authenticated participant and same cancelling account. A cancellation by the other participant or a missing attribution is not presented as success and not automatically retried. |
| Wishlist page stores name/details plus optional category, brand/model, active state; supports deleting and paginating 500 at a time. | Native has basic optimistic-versioned create/edit; additional fields, delete, list paging not implemented here. No arbitrary three-wish cap. |
| Matches.tsx integrates private item photo previews, counterparty profile, open chat and completed-transaction rating; original also has filter tabs/counts and focused links. | These are not implied by the new detail. Current checkpoint has no detail images, profile/chat/rating actions or dedicated tab counts; existing cursor/scoping domain remains separate. |

The item prices in legacy detail come from the **current** related item rows; quantities and assigned cash come from the match. The native copy labels rather than invents a historical catalog price.

Unit fixtures send only mocked MarketTransport requests; include both participant sides, mixed cash, multiple quantities, legacy cash-only, unavailable lines, deleted/foreign matches, cross-match line rejection and ambiguous receipt attribution. Existing native feature-only Android compile and Swift parser results relate to wave6, not the changed wave7 UI. This checkpoint does not certify Apple/Android runtime, a signed-in staging session, an APK, or release.

## Executed independently of a mobile SDK

The exact common feature sources (excluding platform Ktor engine wiring), A1 Api.kt at 491c56618cc83ce95ff773be1010b4076c32ec88 and four test classes compiled with Kotlin 2.2.20, kotlinx serialization 1.9.0, coroutines 1.10.2 and JUnit 4.13.2: **32 tests passed**, including 5 new detail/receipt tests. The two native UI files were not compiled in this wave. Counterexample in a separate offline copy: dropping only the cancel actor comparison made the intended ambiguous-cancellation test fail (1 failure / 5); the tested candidate itself was not modified. No writes to real accounts, checkout/payment, production app or main.
