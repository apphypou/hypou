# Explore – iOS behavioral gate

Source: React main resolved to `839519f793dbe1bbe12760b76f4c18b2fba9138f`. Source parity is not a TestFlight build or server claim.

| Flow | What matches / what remains |
|---|---|
| Guest or signed-in viewer shares the current ad | `src/pages/Explorar.tsx` calls `src/lib/share.ts` with the selected item, BRL caption and `https://app.hypou.app/item/{id}`. `ProductRoutes.tsx` declares the public item redirect. This checkpoint adds the same URL/subject/caption through the iOS system sheet on the feed and detail. No recipients, session, asset URL, location or advertiser ID attached. Only persisted UUIDs already visible on the current surface can be shared. No clipboard write or automatic send, no share from the seller screen, preview or unavailable item. The sheet is cleared on scope revocation. No backend call or new route needed to send; native handling of an *incoming* shared link is a separate host gap. |
| Explore feed → detail → profile → back | Selected listing, stable scroll anchor, active stock and protected seller request already exist; fixture gate ff68aee has the 15-item path. React uses a swipe deck with next item preloading; the iOS screen is still a scrolling feed. No flick/gesture parity or media network proof. |
| Favorites | React adds/removes `userId,itemId`, disables duplicate requests and invalidates saved lists. No equivalent authenticated mutation or list sync is in the iOS Explore host; don't show a fake bookmark or report it as shipped. |
| Advertiser | React `src/pages/PerfilUsuario.tsx` loads active inventory, wishes, ratings, comments and offers report/block. iOS displays authorized name/location/bio, aggregate score and completed trades; seller inventory/wishes/review list, report/block remain gaps. Account Settings unblock alone does not establish profile block parity. |
| Sharing QA | Offline Kotlin tests validate exact ID, formatted caption, fixed origin, no private fields, correct surface and lifetime, negative fixtures plus positive control. Native sheet presentation/cancel and incoming URL route must be checked on Apple hardware/simulator separately; do not actually send any message during QA. |
