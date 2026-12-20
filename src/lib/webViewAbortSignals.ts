// Older WebViews support fetch cancellation but lack these static helpers.
// Install them before auth starts, including for queries fired after login.
if (typeof AbortSignal !== "undefined" && typeof AbortController !== "undefined") {
  AbortSignal.timeout ??= (ms) => {
    const controller = new AbortController();
    setTimeout(() => controller.abort(new DOMException("Request timed out", "TimeoutError")), ms);
    return controller.signal;
  };

  AbortSignal.any ??= (signals) => {
    const controller = new AbortController();
    const sources = Array.from(signals);
    const cancel = (event: Event) => {
      for (const source of sources) source.removeEventListener("abort", cancel);
      controller.abort((event.target as AbortSignal).reason);
    };
    const aborted = sources.find(source => source.aborted);
    if (aborted) controller.abort(aborted.reason);
    else for (const source of sources) source.addEventListener("abort", cancel);
    return controller.signal;
  };
}
