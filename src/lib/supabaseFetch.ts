export const fetchWithUploadTimeout: typeof fetch = (input, init) => {
  const request = input instanceof Request ? input : undefined;
  const url = new URL(request?.url ?? String(input));
  const method = (init?.method ?? request?.method ?? "GET").toUpperCase();
  if (!url.pathname.startsWith("/storage/v1/object/") || !["POST", "PUT"].includes(method)) {
    return fetch(input, init);
  }
  const callerSignal = init?.signal ?? request?.signal;
  const timeout = new AbortController();
  const timer = setTimeout(() => timeout.abort(new DOMException("Upload timed out", "TimeoutError")), 120000);
  return fetch(input, {
    ...init,
    signal: callerSignal ? AbortSignal.any([callerSignal, timeout.signal]) : timeout.signal,
  }).finally(() => clearTimeout(timer));
};
