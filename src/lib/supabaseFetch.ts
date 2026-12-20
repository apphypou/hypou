import "./webViewAbortSignals";

export const fetchWithSupabaseTimeout: typeof fetch = (input, init) => {
  const request = input instanceof Request ? input : undefined;
  const url = new URL(request?.url ?? String(input));
  const method = (init?.method ?? request?.method ?? "GET").toUpperCase();
  const storageRequest = url.pathname.startsWith("/storage/v1/object/") && ["POST", "PUT", "HEAD"].includes(method);
  const grantType = url.searchParams.get("grant_type") ?? "";
  const tokenRequest = method === "POST" && url.pathname === "/auth/v1/token";
  const authRequest = (method === "PUT" && url.pathname === "/auth/v1/user") ||
    (method === "POST" && (
      ["/auth/v1/logout", "/auth/v1/signup", "/auth/v1/verify", "/auth/v1/resend", "/auth/v1/recover"].includes(url.pathname) ||
      (tokenRequest && ["password", "refresh_token", "pkce"].includes(grantType))
    ));
  let timeoutMs: number;
  if (tokenRequest && grantType === "id_token") {
    timeoutMs = 20_000;
  } else if (authRequest) {
    // Leave time for the auth SDK to drain queued session reads and release its lock.
    timeoutMs = 5_000;
  } else if (storageRequest) {
    const signing = url.pathname.startsWith("/storage/v1/object/sign/");
    timeoutMs = signing || method === "HEAD" ? 8_000 : 120_000;
  } else {
    return fetch(input, init);
  }

  const callerSignal = init?.signal ?? request?.signal;
  const deadline = AbortSignal.timeout(timeoutMs);
  return fetch(input, {
    ...init,
    signal: callerSignal ? AbortSignal.any([callerSignal, deadline]) : deadline,
  });
};

export const LOCAL_LOGOUT_SESSION_CHANGED = "hypou_local_logout_session_changed";

export function guardAndroidLocalLogout(readSession: () => Promise<string | null>): typeof fetch {
  return async (input, init) => {
    const request = input instanceof Request ? input : undefined;
    const url = new URL(request?.url ?? String(input));
    if (url.pathname !== "/auth/v1/logout" || url.searchParams.get("scope") !== "local") {
      return fetchWithSupabaseTimeout(input, init);
    }

    const authorization = new Headers(init?.headers ?? request?.headers).get("Authorization");
    const ownsStoredSession = async () => {
      const stored = await readSession();
      const token = stored && JSON.parse(stored)?.access_token;
      return !!token && authorization === `Bearer ${token}`;
    };
    // A conflict leaves GoTrue's session intact, including when the old request timed out.
    const sessionChanged = () => Response.json({ error_code: LOCAL_LOGOUT_SESSION_CHANGED }, { status: 409 });
    if (!(await ownsStoredSession())) return sessionChanged();
    let response: Response;
    try {
      response = await fetchWithSupabaseTimeout(input, init);
    } catch (error) {
      if (!(await ownsStoredSession())) return sessionChanged();
      throw error;
    }
    return await ownsStoredSession() ? response : sessionChanged();
  };
}
