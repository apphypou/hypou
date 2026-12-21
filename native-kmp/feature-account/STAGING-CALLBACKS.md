# Native preview auth return (not a production registration)

The deployed Capacitor application uses `hypou://auth-callback` (src/lib/authRedirect.ts).
The independent preview uses ONLY `app.hypou.nativepreview`. Do not register the release scheme
in preview, add allow-all filters, or log incoming URLs, PKCE verifiers or callback codes.

## Supabase sandbox only
The operator must allow these exact three additional redirect URLs in the sandbox Auth URL configuration:

- `app.hypou.nativepreview://auth-callback/onboarding`
- `app.hypou.nativepreview://auth-callback/reset-password`
- `app.hypou.nativepreview://auth-callback/explorar`

Custom email templates must preserve the confirmation/redirect target rather than always forcing Site URL.
The repository's supabase/config.toml does not establish live redirect allowlists or template settings.
If the return URI is not allowed, Supabase may fall back to Site URL; a successful email send is not
proof that the mobile callback works. See https://supabase.com/docs/guides/auth/redirect-urls .
Keep the default OTP-only mode until callback routing and the sandbox are ready. Do not change production.

## Host integration (owned by the app target)
- Android: use a debug-source-set intent filter on the receiving activity with VIEW + DEFAULT + BROWSABLE.
  Exactly match scheme `app.hypou.nativepreview`, host `auth-callback`, and literal paths
  `/onboarding`, `/reset-password`, `/explorar`; do not register `hypou` or an unrestricted scheme.
  Handle cold launch and onNewIntent, select the account tab, hand the unlogged URL once to the
  Account controller, and clear the pending Intent after processing. Do not consume before the
  controller and secure pending-flow store are initialized.
- iOS: debug target CFBundleURLTypes / CFBundleURLSchemes includes only `app.hypou.nativepreview`
  for this flow (Google SDK callback scheme is a separate provider concern). Forward from **one**
  SwiftUI onOpenURL, or a SceneDelegate if using scenes; a custom UIKit AppDelegate-only app handles
  application(_:open:options:). Do not also dispatch on a child view. Route to account before rendering
  the resulting state; avoid logging codes or sending them to analytics. A signed-in app may reject a
  callback: do not force navigation into reset-password just because the URL path asked for it.
- Both: call service.configureEmailLinks(AccountEmailLinks(a dedicated environment-specific secure vault,
  platform PKCE factory)) before creating a link-based request or consuming a cold launch. Never reuse
  the account-session slot as the pending-link slot. NativeAccountPKCE / AndroidAccountPKCE use platform
  crypto. Use a system authentication session for browser OAuth, or native Apple/Google credential APIs.
  The OAuth provider's own callback is configured with Supabase, not directly swapped for the app scheme.

## Acceptance
A valid, current pending verifier, exact route and matching owner are mandatory. The return is one-shot.
Signed-in account A must remain A when the server returns a credential for B. Recovery grants no new
token to other features prior to confirmed password update. Exercise cold, warm, cancelled, replayed,
wrong-scheme, switched-owner and expired cases against test identities; a Gradle compile or a fixture
test alone is not real provider/device acceptance.
