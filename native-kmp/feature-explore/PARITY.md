# Explore parity checkpoint

Compared with git snapshot `839519f793dbe1bbe12760b76f4c18b2fba9138f`. This is not evidence of TestFlight build 79 provenance.

| Rule / failure | Reference | Native behavior |
|---|---|---|
| Guest feed | `src/services/itemService.ts:getPublicExploreItems` and `src/pages/Explorar.tsx` | Anonymous reads, active + positive stock + inner image, stable newest/ID order, 30-row pages, no account data. |
| Personalized feed | `src/services/exploreService.ts:getAdaptiveExploreItems`, SQL `20261019120000_item_inventory.sql` | Authenticated ranking RPC; hydrate active stock in returned order. Limit excluded list to 2,000; revisit an exhausted authenticated feed once (no infinite retry if still empty). |
| Explicit user hiding/filter changes | `Explorar.tsx:feedIdentity, advanceCard, restartingFeed` | Dismissed ids live only for the current criteria / pass. A changed criteria starts fresh. The end of a dismissed pass can revisit inventory; a confirmed unavailable item is **not** a user dismissal and can reappear when relisted. |
| Revalidate earlier pages | `getAvailableExploreIds` | Bounded read batches (40 ids) validate visible buffered rows when appending. Drop confirmed missing rows, replace refreshed metadata without reordering, don't classify HTTP errors as sold or remove cached rows. |
| Price / categories defaults | `src/lib/exploreFilters.ts` | Integer centavos, no upper bound by default, inclusive zero allowed. iOS/Android store only categories/price bounds (no account or search data). Current UI can use condition, search and sort without storing search terms. |
| Blocking | SQL `20261019120000_item_inventory.sql:adaptive_feed`; `20261022210000_qa_privacy_and_signup_limits.sql`; `src/services/searchService.ts` | Adaptive RPC excludes both directions on server; item RLS constrains hydration and availability. Auth search explicitly excludes own ID and outgoing blocks (query failure returns error). Backend/RLS was read, **not** exercised on real users. |
| Back navigation | Existing Explore focused ad + seller navigation | Shared reducer anchors by ad ID + intra-row offset. On removal chooses the next surviving neighbour from the **original** order (then previous), never unrelated data at the old index. Compose scrolls its native list to the resolved ID, SwiftUI keeps feed/detail mounted and restores via ScrollViewReader on remount/reorder. |

**Recorded evidence (fixtures, not production):** 15 listings across multiple pages; restore selected row 13 at 123 px, and a selected row reordered from index 2 to 6 with its 77 px inset. When removed, neighbour `d` at its current index wins instead of new row at the saved number. Offline/HTTP failure does not delete buffered rows.

**Outstanding device/staging parity:** SwiftUI typecheck and device measurements, physical Android scroll measurements, adaptive rank/RLS with approved accounts, live realtime invalidation (web also checks the foreground card every 30 s), media orientation/cropping/video, offers/favorites/moderation transactions, real-time inventory race and seller profile ratings/catalog. No production calls, writes, sign-in, distribution, or private data in this checkpoint.
