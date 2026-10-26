export const parseNativeAppUrl = (url: string) => {
  if (!/^hypou:\/\/(?:usuario|auth-callback)(?:[/?#]|$)/i.test(url)) return null;
  try {
    // Older Android WebViews treat custom schemes as opaque paths.
    return new URL(url.replace(/^hypou:/i, "https:"));
  } catch { return null; }
};
