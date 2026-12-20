// Retain a bounded set of decoded images, not just resolved promises. Otherwise
// WebKit may discard the pixels before the next card is mounted.
const imagePreloadCache = new Map<string, { image: HTMLImageElement; promise: Promise<void>; ready: boolean }>();
const videoPreloadCache = new Map<string, Promise<void>>();
const MEDIA_PRELOAD_TIMEOUT_MS = 8000;
const isSmallImage = (src: string) => /[?&](?:variant=(?:thumb|blur)|width=(?:64|240))(?:&|$)/.test(src);

export function getDecodedImage(src: string | null | undefined, crossOrigin?: "anonymous"): HTMLImageElement | undefined {
  const cached = imagePreloadCache.get(`${crossOrigin ?? "default"}:${src}`);
  return cached?.ready ? cached.image : undefined;
}

// The protected gateway returns no-store redirects. Reusing its URL in a second
// img can repeat authorization and transfer on WebKit. Keep the already fetched
// bytes with the decoded image; the same bounded in-memory cache owns both.
async function preparedImageSource(src: string, crossOrigin: "anonymous", priority: "high" | "low" | "auto", signal: AbortSignal): Promise<string> {
  if (crossOrigin !== "anonymous" || !src.includes("/functions/v1/item-media/item-images/")) return src;
  const response = await fetch(src, { credentials: "omit", priority, signal });
  if (!response.ok) throw new Error(`Image request failed (${response.status})`);
  const blob = await response.blob();
  if (!blob.type.startsWith("image/")) throw new Error("Invalid image response");
  return new Promise<string>((resolve, reject) => {
    const reader = new FileReader();
    reader.onload = () => typeof reader.result === "string" ? resolve(reader.result) : reject(new Error("Invalid image bytes"));
    reader.onerror = () => reject(new Error("Unable to prepare image"));
    reader.readAsDataURL(blob);
  });
}

export function preloadImage(src: string | null | undefined, crossOrigin?: "anonymous", priority: "high" | "low" | "auto" = "auto"): Promise<void> {
  if (!src) return Promise.resolve();

  const key = `${crossOrigin ?? "default"}:${src}`;
  const cached = imagePreloadCache.get(key);
  if (cached) {
    if (priority === "high") cached.image.fetchPriority = priority;
    imagePreloadCache.delete(key);
    imagePreloadCache.set(key, cached);
    return cached.promise;
  }

  const img = new Image();
  img.fetchPriority = priority;
  if (crossOrigin) img.crossOrigin = crossOrigin;
  const controller = new AbortController();
  let timer: ReturnType<typeof setTimeout>;
  const preload = new Promise<void>((resolve, reject) => {
    timer = setTimeout(() => {
      const error = new DOMException("Image preload timed out", "TimeoutError");
      controller.abort(error);
      reject(error);
    }, MEDIA_PRELOAD_TIMEOUT_MS);
    let loaded = false;
    let decodeFailed = false;
    img.onload = () => {
      loaded = true;
      if (typeof img.decode !== "function" || decodeFailed) resolve();
    };
    img.onerror = () => reject(new Error(`Failed to preload image: ${src}`));

    const load = (source: string) => {
      if (controller.signal.aborted) return;
      img.src = source;
      if (typeof img.decode === "function") {
        img.decode().then(resolve).catch(() => {
          decodeFailed = true;
          if (loaded) resolve();
        });
      }
    };
    if (crossOrigin === "anonymous" && src.includes("/functions/v1/item-media/item-images/")) {
      void preparedImageSource(src, crossOrigin, priority, controller.signal).then(load, reject);
    } else {
      load(src);
    }
  }).finally(() => clearTimeout(timer));

  const entry = { image: img, promise: preload, ready: false };
  imagePreloadCache.set(key, entry);
  void preload.then(() => { entry.ready = true; }, () => undefined);
  const small = isSmallImage(src);
  const sameSizeKeys = [...imagePreloadCache.keys()].filter((cachedKey) =>
    isSmallImage(cachedKey.slice(cachedKey.indexOf(":") + 1)) === small);
  if (sameSizeKeys.length > (small ? 24 : 16)) {
    imagePreloadCache.delete(sameSizeKeys[0]);
  }
  preload.catch(() => {
    if (imagePreloadCache.get(key)?.promise === preload) imagePreloadCache.delete(key);
  });

  return preload;
}

export function preloadImages(srcs: Array<string | null | undefined>): Promise<void[]> {
  return Promise.all(srcs.filter(Boolean).map((src) => preloadImage(src)));
}

export function preloadVideo(src: string | null | undefined): Promise<void> {
  if (!src) return Promise.resolve();

  const cached = videoPreloadCache.get(src);
  if (cached) {
    videoPreloadCache.delete(src);
    videoPreloadCache.set(src, cached);
    return cached;
  }

  const preload = new Promise<void>((resolve, reject) => {
    const video = document.createElement("video");

    const cleanup = () => {
      clearTimeout(timer);
      video.removeEventListener("loadeddata", onReady);
      video.removeEventListener("canplay", onReady);
      video.removeEventListener("error", onError);
    };
    const onReady = () => {
      cleanup();
      resolve();
    };
    const onError = () => {
      cleanup();
      reject(new Error(`Failed to preload video: ${src}`));
    };
    const timer = setTimeout(() => {
      cleanup();
      video.removeAttribute("src");
      video.load();
      reject(new DOMException("Video preload timed out", "TimeoutError"));
    }, MEDIA_PRELOAD_TIMEOUT_MS);

    video.preload = "auto";
    video.muted = true;
    video.playsInline = true;
    video.addEventListener("loadeddata", onReady, { once: true });
    video.addEventListener("canplay", onReady, { once: true });
    video.addEventListener("error", onError, { once: true });
    video.src = src;
    video.load();
  });

  videoPreloadCache.set(src, preload);
  if (videoPreloadCache.size > 4) videoPreloadCache.delete(videoPreloadCache.keys().next().value!);
  preload.catch(() => {
    if (videoPreloadCache.get(src) === preload) videoPreloadCache.delete(src);
  });

  return preload;
}

export function preloadVideos(srcs: Array<string | null | undefined>): Promise<void[]> {
  return Promise.all(srcs.filter(Boolean).map((src) => preloadVideo(src)));
}
