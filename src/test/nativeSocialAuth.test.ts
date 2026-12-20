import { afterEach, beforeEach, describe, expect, it, vi } from "vitest";

const mocks = vi.hoisted(() => ({
  appleAuthorize: vi.fn(),
  googleInitialize: vi.fn(),
  googleSignIn: vi.fn(),
  nativeGoogleSignIn: vi.fn(),
  nativeGoogleSignOut: vi.fn(),
  isNativePlatform: vi.fn(),
  getPlatform: vi.fn(),
  signInWithIdToken: vi.fn(),
}));

vi.mock("@capacitor/core", () => ({
  Capacitor: {
    isNativePlatform: mocks.isNativePlatform,
    getPlatform: mocks.getPlatform,
  },
  registerPlugin: (name: string) => {
    if (name === "NativeGoogleSignIn") {
      return {
        signIn: mocks.nativeGoogleSignIn,
        signOut: mocks.nativeGoogleSignOut,
      };
    }

    return {
      authorize: mocks.appleAuthorize,
    };
  },
}));

vi.mock("@capawesome/capacitor-google-sign-in", () => ({
  GoogleSignIn: {
    initialize: mocks.googleInitialize,
    signIn: mocks.googleSignIn,
  },
}));

vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    auth: {
      signInWithIdToken: mocks.signInWithIdToken,
    },
  },
}));

vi.mock("@/lib/observability", () => ({
  createTraceId: () => "native-auth-test",
  logError: vi.fn(),
  logInfo: vi.fn(),
}));

describe("native social auth", () => {
  beforeEach(() => {
    vi.resetModules();
    vi.clearAllMocks();
    vi.unstubAllEnvs();
    mocks.isNativePlatform.mockReturnValue(true);
    mocks.getPlatform.mockReturnValue("ios");
    mocks.signInWithIdToken.mockResolvedValue({ data: { session: { access_token: "session" } }, error: null });
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it("falls back when native Google config is missing", async () => {
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "");
    vi.stubEnv("VITE_GOOGLE_IOS_CLIENT_ID", "");

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("google");

    expect(mocks.googleInitialize).not.toHaveBeenCalled();
    expect(mocks.googleSignIn).not.toHaveBeenCalled();
    expect(mocks.signInWithIdToken).not.toHaveBeenCalled();
    expect(result).toEqual({ handled: false, authenticated: false, error: null });
  });

  it("uses the iOS native Google bridge nonce as the raw Supabase nonce", async () => {
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "web-client-id.apps.googleusercontent.com");
    vi.stubEnv("VITE_GOOGLE_IOS_CLIENT_ID", "ios-client-id.apps.googleusercontent.com");
    const header = btoa(JSON.stringify({ alg: "none" }));
    const payload = btoa(JSON.stringify({ nonce: "hashed-google-token-nonce" }));
    mocks.nativeGoogleSignIn.mockResolvedValue({
      idToken: `${header}.${payload}.signature`,
      accessToken: "google-access-token",
      nonce: "raw-google-nonce",
    });

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("google");

    expect(mocks.nativeGoogleSignIn).toHaveBeenCalledWith({
      clientId: "web-client-id.apps.googleusercontent.com",
      scopes: ["email", "profile"],
    });
    expect(mocks.googleInitialize).not.toHaveBeenCalled();
    expect(mocks.googleSignIn).not.toHaveBeenCalled();
    expect(mocks.signInWithIdToken).toHaveBeenCalledWith({
      provider: "google",
      token: `${header}.${payload}.signature`,
      access_token: "google-access-token",
      nonce: "raw-google-nonce",
    });
    expect(result).toEqual({ handled: true, authenticated: true, error: null });
  });

  it("passes a hashed nonce to Google and the raw nonce to Supabase on Android", async () => {
    mocks.getPlatform.mockReturnValue("android");
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "web-client-id.apps.googleusercontent.com");
    const header = btoa(JSON.stringify({ alg: "none" }));
    mocks.googleSignIn.mockImplementation(({ nonce }: { nonce: string }) => {
      const payload = btoa(JSON.stringify({ nonce }));
      return Promise.resolve({
        idToken: `${header}.${payload}.signature`,
        accessToken: "google-access-token",
      });
    });

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("google");

    const googleSignInOptions = mocks.googleSignIn.mock.calls[0][0];
    const supabasePayload = mocks.signInWithIdToken.mock.calls[0][0];
    expect(mocks.googleInitialize).toHaveBeenCalledWith({
      clientId: "web-client-id.apps.googleusercontent.com",
      scopes: [],
    });
    expect(googleSignInOptions.nonce).toMatch(/^[a-f0-9]{64}$/);
    expect(supabasePayload).toMatchObject({
      provider: "google",
      access_token: "google-access-token",
    });
    expect(supabasePayload.nonce).not.toBe(googleSignInOptions.nonce);
    expect(result).toEqual({ handled: true, authenticated: true, error: null });
  });

  it.each(["No credentials available", "[28444] Developer console is not set up correctly.", "10: Developer error"])("allows browser fallback for Android Google provider failure: %s", async (message) => {
    mocks.getPlatform.mockReturnValue("android");
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "web-client-id.apps.googleusercontent.com");
    mocks.googleSignIn.mockRejectedValue(new Error(message));

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    expect(await startNativeSocialSignIn("google")).toEqual({ handled: false, authenticated: false, error: null });
    expect(mocks.signInWithIdToken).not.toHaveBeenCalled();
  });

  it("does not open browser or show an error when Android Google login is canceled", async () => {
    mocks.getPlatform.mockReturnValue("android");
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "web-client-id.apps.googleusercontent.com");
    mocks.googleSignIn.mockRejectedValue(Object.assign(new Error("The user canceled the sign-in flow."), { code: "SIGN_IN_CANCELED" }));

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    expect(await startNativeSocialSignIn("google")).toEqual({ handled: true, authenticated: false, error: null });
    expect(mocks.signInWithIdToken).not.toHaveBeenCalled();
  });

  it("does not retry a rejected Supabase token through browser OAuth", async () => {
    mocks.getPlatform.mockReturnValue("android");
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "web-client-id.apps.googleusercontent.com");
    mocks.googleSignIn.mockResolvedValue({ idToken: "header.payload.signature" });
    const error = Object.assign(new Error("Unacceptable audience in id_token"), { code: "bad_jwt", status: 400 });
    mocks.signInWithIdToken.mockResolvedValue({ data: { session: null }, error });

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("google");
    expect(result.handled).toBe(true);
    expect(result.authenticated).toBe(false);
    expect(result.error).toBe(error);
  });

  it("signs into Supabase with Apple id token and raw nonce returned by native login", async () => {
    const header = btoa(JSON.stringify({ alg: "none" }));
    const payload = btoa(JSON.stringify({ nonce: "hashed-apple-nonce" }));
    const identityToken = `${header}.${payload}.signature`;
    mocks.appleAuthorize.mockResolvedValue({
      identityToken,
      nonce: "raw-apple-nonce",
    });

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("apple");

    expect(mocks.appleAuthorize).toHaveBeenCalledWith({
      clientId: "app.hypou.mobile",
      scopes: "email name",
    });
    expect(mocks.signInWithIdToken).toHaveBeenCalledWith({
      provider: "apple",
      token: identityToken,
      nonce: "raw-apple-nonce",
    });
    expect(result).toEqual({ handled: true, authenticated: true, error: null });
  });

  it("falls back to browser OAuth when native Apple is unavailable on the device", async () => {
    const error = new Error("Sign in with Apple is unavailable.") as Error & { code: string };
    error.code = "APPLE_SIGN_IN_UNAVAILABLE";
    mocks.appleAuthorize.mockRejectedValue(error);

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("apple");

    expect(mocks.signInWithIdToken).not.toHaveBeenCalled();
    expect(result).toEqual({ handled: false, authenticated: false, error: null });
  });

  it("returns handled false when platform is web", async () => {
    mocks.isNativePlatform.mockReturnValue(false);

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("apple");

    expect(mocks.appleAuthorize).not.toHaveBeenCalled();
    expect(mocks.googleSignIn).not.toHaveBeenCalled();
    expect(mocks.signInWithIdToken).not.toHaveBeenCalled();
    expect(result).toEqual({ handled: false, authenticated: false, error: null });
  });

  it("returns an error when native login does not include an id token", async () => {
    mocks.appleAuthorize.mockResolvedValue({ identityToken: "" });

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("apple");

    expect(mocks.signInWithIdToken).not.toHaveBeenCalled();
    expect(result.handled).toBe(true);
    expect(result.error?.message).toBe("Login nativo não retornou token de identidade.");
  });

  it("releases the first login attempt when Google never completes after account selection", async () => {
    vi.useFakeTimers();
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "web-client-id.apps.googleusercontent.com");
    vi.stubEnv("VITE_GOOGLE_IOS_CLIENT_ID", "ios-client-id.apps.googleusercontent.com");
    mocks.nativeGoogleSignIn.mockReturnValue(new Promise(() => undefined));
    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    let result: Awaited<ReturnType<typeof startNativeSocialSignIn>> | undefined;
    void startNativeSocialSignIn("google").then(value => { result = value; });
    await vi.advanceTimersByTimeAsync(120_000);
    expect(result, "O botão continua carregando porque o retorno do Google nunca encerra").toBeDefined();
    expect(result?.authenticated).toBe(false);
    expect(result?.error?.message).toContain("Google");
    expect(mocks.signInWithIdToken).not.toHaveBeenCalled();
    expect(vi.getTimerCount()).toBe(0);
  });

  it("ignores a Google response that arrives after the attempt expired", async () => {
    vi.useFakeTimers();
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "web-client-id.apps.googleusercontent.com");
    vi.stubEnv("VITE_GOOGLE_IOS_CLIENT_ID", "ios-client-id.apps.googleusercontent.com");
    let finish!: (value: { idToken: string }) => void;
    mocks.nativeGoogleSignIn.mockReturnValue(new Promise(resolve => { finish = resolve; }));
    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    let result: Awaited<ReturnType<typeof startNativeSocialSignIn>> | undefined;
    void startNativeSocialSignIn("google").then(value => { result = value; });
    await vi.advanceTimersByTimeAsync(120_000);
    expect(result).toBeDefined();
    finish({ idToken: "late-google-token" });
    await vi.advanceTimersByTimeAsync(0);
    expect(mocks.signInWithIdToken).not.toHaveBeenCalled();
    expect(vi.getTimerCount()).toBe(0);
  });

  it("releases the Android login when account selection stalls and ignores its late token", async () => {
    vi.useFakeTimers();
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "web-client-id.apps.googleusercontent.com");
    mocks.getPlatform.mockReturnValue("android");
    let finish!: (value: { idToken: string }) => void;
    mocks.googleSignIn.mockReturnValueOnce(new Promise(resolve => { finish = resolve; }));
    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    let result: Awaited<ReturnType<typeof startNativeSocialSignIn>> | undefined;
    void startNativeSocialSignIn("google").then(value => { result = value; });
    await vi.waitFor(() => expect(mocks.googleSignIn).toHaveBeenCalledOnce());
    await vi.advanceTimersByTimeAsync(120_000);
    expect(result?.authenticated).toBe(false);
    expect(result?.error?.message).toContain("Google");

    finish({ idToken: "late-android-google-token" });
    await vi.advanceTimersByTimeAsync(0);
    expect(mocks.signInWithIdToken).not.toHaveBeenCalled();
    mocks.googleSignIn.mockResolvedValueOnce({ idToken: "retry-android-google-token" });
    await expect(startNativeSocialSignIn("google")).resolves.toMatchObject({ authenticated: true });
    expect(mocks.signInWithIdToken).toHaveBeenCalledExactlyOnceWith(
      expect.objectContaining({ token: "retry-android-google-token" }),
    );
  });

  it("returns the Supabase exchange error after the transport deadline", async () => {
    vi.stubEnv("VITE_GOOGLE_WEB_CLIENT_ID", "web-client-id.apps.googleusercontent.com");
    vi.stubEnv("VITE_GOOGLE_IOS_CLIENT_ID", "ios-client-id.apps.googleusercontent.com");
    mocks.nativeGoogleSignIn.mockResolvedValue({ idToken: "header.payload.signature" });
    const timeout = new Error("Signal timed out");
    mocks.signInWithIdToken.mockResolvedValue({ data: { session: null }, error: timeout });

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("google");

    expect(result.authenticated).toBe(false);
    expect(result.error).toBe(timeout);
  });

  it("returns an error instead of leaving the login screen stuck when no session is created", async () => {
    const header = btoa(JSON.stringify({ alg: "none" }));
    const payload = btoa(JSON.stringify({}));
    mocks.appleAuthorize.mockResolvedValue({ identityToken: `${header}.${payload}.signature` });
    mocks.signInWithIdToken.mockResolvedValue({ data: { session: null }, error: null });

    const { startNativeSocialSignIn } = await import("@/lib/nativeSocialAuth");
    const result = await startNativeSocialSignIn("apple");

    expect(result.authenticated).toBe(false);
    expect(result.error?.message).toContain("sessão não foi criada");
  });
});
