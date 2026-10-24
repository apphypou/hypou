# Hypou Android APK Smoke Test

## Artifact

- Package: `app.hypou.mobile`
- Minimum Android: API 24 / Android 7
- Target Android: API 36 / Android 16
- Artifact under test: signed release APK

## Automated Gate

For local-only homologation, run `npm run mobile:preflight -- --android --skip-remote-db`.
This excludes the linked remote database check; validate migrations, RLS and
stored results against the isolated local Supabase separately. The normal
release preflight still checks the remote database and is not replaced by this mode.

### Regression tests and their limits

Run `npm test -- src/test/profileSave.test.tsx src/test/matchService.test.ts src/test/tradeFlow.test.ts src/test/tradeAccess.test.ts` for the critical profile, proposal and chat checks. These also run in the full suite and the targeted mobile preflight.

- `profileSave`: renders the real profile page and calls its real service through a simulated database transport. Checks atomic submission of name, location and bio, failure feedback, preservation of edits, retry and confirmation before success.
- `matchService`: calls the production service and rejects failed or unacknowledged RPC responses before success analytics.
- `tradeFlow`: calls production services through a local PostgreSQL RPC adapter. Executes functions and triggers read from the repository migrations, then independently reads stored rows for proposals, chat, double confirmation, item deactivation and competing-offer cancellation.
- `tradeAccess`: executes the participant policies and guards in PostgreSQL under the `authenticated` role, including outsider access, forged confirmations, forged messages, blocking and suspended accounts.

The PostgreSQL fixture contains only the schema and policies needed for these flows. It does not replay all migrations, verify all production grants or test Supabase HTTP transport, authentication, push delivery or real devices. Passing it is not an end-to-end mobile certification; the emulator and physical-device gates below remain necessary.

Tests must call production code or execute production SQL. Fixed success flags and business rules reimplemented inside tests do not demonstrate application behavior.

- [ ] Targeted Android unit tests pass.
- [ ] Full Vitest suite passes.
- [ ] TypeScript project build passes.
- [ ] ESLint passes.
- [ ] Mobile web build passes with source maps disabled.
- [ ] Android mobile doctor passes.
- [ ] Gradle unit tests pass.
- [ ] Android Lint passes.
- [ ] Release APK signature verification passes.

## Emulator Gate

- [ ] Cold launch shows Hypou splash and login without a development server.
- [ ] Email login, Google login, cancellation, logout, and session restore work.
- [ ] Explore card layout and approved swipe animation match iOS.
- [ ] Like/pass, item detail, matches, and proposals work.
- [ ] Chat sends text and media and opens notification targets correctly.
- [ ] Item creation/editing handles photo, multiple photos, video, retry, and removal.
- [ ] Profile/avatar, settings, sharing, and account-deletion entry points work.
- [ ] Keyboard, bottom navigation, dialogs, system back, and app relaunch work.
- [ ] Audio/video LiveKit calls connect and release media after hang-up.

## Direct APK Gate

- [ ] APK installs outside Android Studio.
- [ ] APK launches with the Mac disconnected.
- [ ] APK is non-debuggable and signed by the expected certificate.
- [ ] Reinstall/update with the same certificate preserves application data.
- [ ] No development URL, source map, key, token, or credential is packaged.

## Physical Device Gate

- [ ] Camera capture and gallery selection use real device media.
- [ ] Video recording/upload works on real hardware.
- [ ] Google native login works with the release certificate.
- [ ] FCM works foregrounded, backgrounded, and terminated.
- [ ] Notification taps open message, proposal/match, missed call, and incoming call targets.
- [ ] LiveKit audio/video works with real microphone, speaker, and cameras.
- [ ] Poor-network recovery and process termination do not corrupt user state.

## Result

The APK milestone can be accepted with physical-device rows recorded as pending. Android/iOS parity cannot be accepted until every physical-device row passes.
