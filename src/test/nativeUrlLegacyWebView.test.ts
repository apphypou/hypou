import { afterEach, beforeEach, expect, it, vi } from 'vitest';
import { getNativeProfilePathFromUrl } from '@/lib/profileLinks';
import { getNativeAuthPathFromUrl } from '@/lib/authRedirect';
const StandardURL = URL;
// Chromium before M130 exposes custom-scheme authority as part of the opaque path.
class LegacyURL extends StandardURL {
  get hostname() { return this.protocol === 'hypou:' ? '' : super.hostname; }
  get pathname() { return this.protocol === 'hypou:' ? `//${super.hostname}${super.pathname}` : super.pathname; }
}
const id = '00000000-0000-4000-8000-000000000001';
beforeEach(() => vi.stubGlobal('URL', LegacyURL));
afterEach(() => vi.unstubAllGlobals());
it('legacy WebView opens a valid native profile', () => {
  expect(new URL(`hypou://usuario/${id}`).hostname).toBe('');
  expect(getNativeProfilePathFromUrl(`hypou://usuario/${id}`)).toBe(`/usuario/${id}`);
  expect(getNativeProfilePathFromUrl(`https://app.hypou.app/usuario/${id}`)).toBe(`/usuario/${id}`);
});
it('legacy WebView preserves recovery path and route params without exposing codes or tokens', () => {
  expect(getNativeAuthPathFromUrl('hypou://auth-callback/reset-password?code=single-use&email=qa%40hypou.local#access_token=private')).toBe('/reset-password?email=qa%40hypou.local');
  expect(getNativeAuthPathFromUrl('hypou://auth-callback//outside.example')).toBe('/explorar');
});
it.each([
  'https://auth-callback/reset-password', 'hypou://evil/reset-password',
  'hypou://auth-callback.evil/reset-password', 'hypou://name@auth-callback/reset-password',
  'hypou://auth-callback:443/reset-password', 'javascript://auth-callback/reset-password',
])('rejects an untrusted callback %s', (url) => expect(getNativeAuthPathFromUrl(url)).toBeNull());
it.each([
  `hypou://usuario.evil/${id}`, `hypou://name@usuario/${id}`, `hypou://usuario:443/${id}`,
  `https://evil.example/usuario/${id}`, 'hypou://usuario/not-a-uuid',
])('rejects an untrusted profile %s', (url) => expect(getNativeProfilePathFromUrl(url)).toBeNull());
