# HYPOU iOS · J31 · Backend staging gate (HOLD)

## Evidence, not assumptions

- Backend source restored from the production *reference checkout's Git commit*, `d0c18bde135f7a9eb674ad1a1eaec3567e40676b`. This is evidence of versioned contracts, not of what has actually been deployed.
- Git's sparse checkout omitted the `supabase` folder. Isolated source extraction contains 235 versioned SQL migrations, 13 Edge Function directories plus shared code, and one SQL test (`supabase/tests/wishlist_save.sql`).
- Cloud executor has no Supabase CLI, Docker, Podman, Docker socket, PostgreSQL commands or Deno. No PostgreSQL process, Supabase project, or API was contacted. A local stack cannot be certified here merely by installing a CLI executable.
- Versioned migrations rely on Supabase auth/storage and extensions (including pg_trgm, pg_net and pg_cron). Eleven migrations involve scheduling/network-related operations. A vanilla PostgreSQL instance or a substitute mock DB is insufficient to establish current RLS, Auth, Storage, PostgREST, or Edge Function semantics.
- The existing wishlist test dynamically picks the first Auth user. Do not run it in a real/persistent project or against customer data; use a disposable, synthetic-only fixture DB and review the test before running. No such test has been executed.

## 1. Local stack preparation (owner-approved clean sandbox only)

1. Provision a disposable isolated machine with official Supabase CLI and an OCI runtime supported by the CLI. Record CLI version, pinned Docker image identities, source revision and test timestamp. Bind local services to the test machine; do not pair with any cloud project.
2. Create **new** local stack configuration and generated local test identity. Do not copy project ID, production credentials or live service configuration from the reference. Use the checked-out migrations and reviewed Edge source only. Keep private config outside version control. Do not point the reconstructed native app at a public backend.
3. Before migration application, enforce deny-by-default outbound network policy for all database, containers, Edge runtime and workers; permit only communication within the isolated test stack (including local mail sink and mock services). Perform installation/image downloads separately. Review migration side effects and block actual jobs/deliveries; do not start outbound workers, e-mail, payment, moderation APIs, monitoring, real APNs or FCM. Examples of migrations with network/schedule dependencies include `20260820133000_independent_database_monitoring.sql`, `20260927125200_background_worker_schedule.sql`, `20260927125400_push_outbox.sql`, `20261108008000_skip_background_dispatch_without_capacity.sql`. Check all applicable migrations, not these four alone.
4. Apply the migration chain in order from the pinned revision in this sandbox. Capture each migration's success/failure, extension versions, schema migration head, DB schema contract match against generated types, and provisioning of storage buckets/RPCs. Stop on missing prerequisites or drift. Any local-only adaptation (including jobs configuration) must be separately recorded; a modified emulation cannot be labelled exact production-schema parity.
5. Provision Edge functions and verify required configuration against reviewed source. Use local sinks/stubs for mail, moderation, push and calls; never supply real API keys. Record which paths are mocks vs local live services. A successful DB migration alone does not verify Edge Function dependencies.
6. Create exactly two synthetic test accounts (A/B), verified using the local Auth flow/mail sink; separate client sessions and no real emails/files. Prepare A's and B's visible active listing with original synthetic photographs, each account's own saved item/wishlist and at least one completed and one pending proposal generated through the app workflow. Keep a run identifier and record fixture IDs in restricted internal QA notes only.
7. Test through start → actual account/member host → UI/normal service client. Exercise permitted paths with both participants; confirm private account state is correctly scoped after logout/account switch through normal UX, not arbitrary requests against real or other people's data. Capture observed app result, sanitized status/receipt type, expected ownership and outcome. Record pass/fail/not tested per case. Remove disposable environment after verification.

## 2. Staging acceptance matrix

If a local stack remains unavailable: use a new explicitly authorized staging Supabase project with the same schema revision, separate Auth/users, Storage, Edge functions, e-mail sink, and APNs/LiveKit environment. Staging infrastructure approval and independent verification of the host/project and app ID are prerequisites; do not reuse the deployed service or production accounts. Build debug with the local staging-only configuration from the iOS staging guide; use only a public publishable key in the app. The app preflight checks consistency—not whether a server is truly staging.

| Flow | Contract from versioned source | Evidence required |
|---|---|---|
| Account | Auth signup/verify/resend/token/recover/user/logout; profiles, user_categories, replace_user_categories | A/B signup and OTP via isolated mail; confirm session restoration after restart, password reset, correct profile/onboarding/settings. Switch from A to B through regular app logout/login. B sees only B private state and no stale A screen. No tokens, passwords, OTPs or addresses in evidence. |
| Explore and saved | adaptive_feed, items, item_images, item_videos, public_profiles, favorites, get_wish_matches, get_profile_completed_trades | Both accounts see eligible catalogue; filter, detail and saved read/write. After restart and switching accounts, favorites and private wishes remain distinct. Empty state and cancellation reflect actual records, not mock rows. |
| Portfolio and ratings | items; matches/match_items; ratings; get_user_ratings_with_items; wishlist_items | Complete a synthetic exchange and check profile counters and ratings vs resulting normal-app records; saved list opens correct detail. Add/edit/pause/delete own wish and re-open. |
| Listing and storage | items; item-media Edge Function, item-images and item-videos; append_item_image; moderate-item; my_item_moderation_receipt; validate-item-price; soft_delete_item | Draft, photo upload, reorder/focal data, visible preview/read-back, item creation and moderation receipt, explicit publish/update/delete; validate normal retry/owner continuity. Verify actual stored synthetic image assets and metadata. Stub moderation when external costs/providers are disabled and label it accordingly. |
| Proposals and trades | create_proposal_with_receipt and get_proposal_submission_receipt; matches, match_items, ratings | A proposes eligible listing to B, B receives; explicit accept/refuse/cancel and completion steps; refresh receipts and ensure only one trade for known retry. No automatic approval. |
| Chat and media | conversation_page, send_message, messages/read state, profiles.chat_terms_accepted_at; storage and attachment paths | A/B perform normal conversation and explicit consent, send/receive text and synthetic media, check read state and retry semantics. Reopen after backgrounding; verify no private cache content from previous account. Consent cancellation makes no send. |
| Deletion | delete-account Edge Function | Test only on disposable account A after other cases; require actual explicit confirmation, session removal, appropriate account data cleanup, normal error state when confirmation cannot be obtained. |
| Push/APNs | register_device_token, unregister_device_token, push_is_current, background jobs and send-push | Separate signed Debug iPhone and independent APNs development project/topic; user authorizes notifications; deliver one harmless synthetic notice and confirm teardown on logout. **Versioned send-push uses production APNs endpoint**; do not use as-is for delivery in this sandbox. Payload owner attribution is not proven by current reference. Until independently supported staging routing, leave tap ingress unavailable. |
| Social login and calls | Apple/Google provider config; livekit-token, call_sessions and signaling; native iOS adapters | Independent provider clients/signing/callbacks, dedicated LiveKit room/service, explicit consent, real connection media to the synthetic counterpart and release on end/background/account switch. No provider SDK, identity or delivery may be declared live based only on a stub. |
| Deep / universal links | Associated Domains, staging AASA vs app router | Dedicated staging hostname(s), exact Debug App ID/AASA paths and matching router; cold/warm open and correct authenticated conversation. Current reference AASA is production user-profile route; neither item nor chat universal links on the dev app are established. |
| Sign and deliver | Apple Debug entitlements & project | Mac/Xcode and dedicated iPhone. Verify actual built app with preflight, capability receipt, local install and app smoke. TestFlight/production deployment is separately authorized. |

## 3. Exit gates

- Local source inventory and offline QA: available (does not validate live backend).
- Full disposable migration apply and schema reconciliation: **NOT RUN**.
- Auth, PostgREST/RLS normal owner-scoped workflows, Storage, Edge end-to-end with actual local services: **NOT RUN**.
- Provider services and signed physical iPhone, provisioned staging universal links: **NOT RUN**.
- No production, credentials, external database, account operation, infrastructure or deploy performed.

Proceed with isolated setup only after verified environment and explicit test-project authorization; otherwise keep the port in HOLD for live backend claims.

## Appendix: SQL definition inventory (source inspection only)

Found a versioned CREATE FUNCTION / CREATE OR REPLACE FUNCTION declaration for all 16 selected native RPC names. Last matching migration filename:

| RPC | Latest definition found |
|---|---|
| get_my_blocked_users | 20261023103000_blocked_profile_directory_access.sql |
| register_device_token | 20261022190000_local_qa_business_guards.sql |
| unregister_device_token | 20260905120000_security_hardening.sql |
| replace_user_categories | 20260926140000_fix_media_validation_and_interests.sql |
| adaptive_feed | 20261019120000_item_inventory.sql |
| get_wish_matches | 20261215203000_automatic_wish_matches.sql |
| get_profile_completed_trades | 20261023100000_public_profile_completed_trades.sql |
| get_user_ratings_with_items | 20261022110000_filter_hidden_items_from_public_ratings.sql |
| append_item_image | 20261116133000_reuse_committed_item_image_append.sql |
| create_proposal_with_receipt | 20261107231000_canonical_proposal_receipt_items.sql |
| get_proposal_submission_receipt | 20261107230000_proposal_submission_receipts.sql |
| my_item_moderation_receipt | 20261116180000_read_item_moderation_receipt.sql |
| soft_delete_item | 20261022190000_local_qa_business_guards.sql |
| conversation_page | 20260927121000_paginate_conversations.sql |
| send_message | 20261116123000_chat_audio_send_idempotency.sql |
| push_is_current | 20261022200000_media_cleanup_and_push_eligibility.sql |

Definition presence does not prove effective overloads, grants, policy semantics, correct request/response types or deployment. Complete a clean migration + actual app-path verification before asserting compatibility.
