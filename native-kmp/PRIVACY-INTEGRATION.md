# Isolated security composite, not a release

Base stable 0e45649663a1fc52f6edb6ec50153c39829565af, with native instrumentation wiring from ab99f58edf84dd54dd4f2d7431b1cdc2ccf6f8b0. Feature source imported at exact reviewed commits (no provider, voice-call or trade-history prototype):
- Account 4bcdcdbd1a0df5f6d84ab6a7d8bb13fee8c7649b: owner-bound OTP recovery, stale editor/callback protection.
- Explore 1f2a6ee161f8367cd4865794cc2f901e8991aa69: guest profile denial; invalidates protected state on 401/403.
- Market 372d24795064085a0d1cc2a31519e00f3c197131: stale picker/outbox operations and wrong-owner staging rejected.
- Comms adc0c87b480f9adde25bc115c088233541624f10: late media/network completion rejected after owner change.

Both native hosts pass an immutable, revalidated listing/seller pair; guests go to login, not the proposal. Confirmed block receipts invalidate and remount only the originating current member. Guest HTTP only permits precise active/in-stock listing projections and one existence lookup per user ID. No guest access to biography or ratings. No SDK keys, store distribution, production calls or real accounts.

OAuth and email callback URLs remain disabled in this composition: enable only after a single OS-to-account handoff, dedicated PKCE storage and an externally confirmed staging redirect allowlist. OTP UI remains available. No test claim for external provider, APNs, FCM, physical device, managed auth or store release. To validate run all six Gradle JVM suites, debug APK, then host UI tests and isolated permission checks. Features vendor their own device-test sources; compile-only tests are not device runs.
