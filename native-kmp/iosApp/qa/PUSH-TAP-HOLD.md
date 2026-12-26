# Push tap route: explicit HOLD

APNs registration has its own opt-in path; navigation from notification taps is not activated.

Read-only production source comparison:
- `src/hooks/usePushRegistration.ts` routes native notification taps through `notificationPath`.
- `src/lib/notificationPath.ts` uses top-level data keys `type` and `conversation_id` for `message`, `call`, `missed_call`.
- `supabase/functions/send-push/index.ts` creates APNs payload `{aps,...opts.data}`. Its trusted request `user_id` selects device rows, but is not automatically forwarded into the device payload. The optional `delivery_id` is supplied by the background worker.
- `supabase/migrations/20260730100000_fix_ios_missed_call_delivery.sql` sends `type`, `call_session_id`, `conversation_id` and `kind`; no recipient.
- `supabase/migrations/20260927125400_push_outbox.sql`: the receipt has a UUID job ID and device-token hash; access is service-role-only. It is not a client delivery-to-recipient lookup. Do not modify privileges or use a service credential in the iOS app.

Fixture contract:
- Strict known chat notification kinds, explicit default action, remote trigger, canonical UUID conversation and delivery fields. No arbitrary URLs, user identifiers in the raw payload, alert text, foreground commands, silent push, or calls initiated/accepted.
- Separate trusted delivery/recipient/thread proof, current account and route, and an existing authenticated conversation-membership read. This is an internal type tested with offline fixtures, not an invented payload field or real receipt endpoint.
- Unknown/unbound taps are discarded before any network/read or navigation. If membership or the route fails, no conversation is opened. Pre-auth/previous-account intents are not queued. Staging opt-in is mandatory.
- There is currently **no host notification-tap delegate or automatic replay on warm or cold launch**. The adapter is deliberately not connected.

To activate on a signed staging app: establish an account-bound, delivery-specific, authenticated recipient/target confirmation contract; specify legacy/uncorrelated payload handling; establish environment and APNs sandbox/topic separation; exercise warm and cold app launches, cross-account transitions, revoked sessions, stale taps, app-open fallback, duplicate taps, call action safety and member access denial on iPhone. Existing proof code must be connected to that verified contract and actual iOS lifecycle, never to caller-supplied owner fields alone. No changes to existing backend or production app are required to run these offline fixtures.
