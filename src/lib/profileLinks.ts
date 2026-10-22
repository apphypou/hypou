const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i;
export const validProfileId = (id?: string) => !!id && UUID.test(id);
export const getNativeProfilePathFromUrl = (url: string) => {
  try {
    const u = new URL(url);
    const path = u.protocol === "hypou:" && u.hostname === "usuario" ? `/usuario${u.pathname}`
      : u.protocol === "https:" && ["app.hypou.app", "hypou.app", "www.hypou.app"].includes(u.hostname) ? u.pathname : "";
    const match = /^\/usuario\/([^/]+)$/.exec(path);
    return match && validProfileId(match[1]) ? `/usuario/${match[1]}` : null;
  } catch { return null; }
};
