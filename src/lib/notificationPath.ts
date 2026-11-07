export const notificationPath = (notification: { type?: string; data?: Record<string, unknown> }, fallback = "/partidas") => {
  const data = notification.data || {};
  if (notification.type === "proposal") {
    return typeof data.match_id === "string" ? `/partidas?proposta=${encodeURIComponent(data.match_id)}` : "/partidas";
  }
  if (notification.type === "wishlist_item" && typeof data.item_id === "string") {
    return `/explorar?item=${encodeURIComponent(data.item_id)}`;
  }
  if ((notification.type === "message" || notification.type === "missed_call" || notification.type === "call") && typeof data.conversation_id === "string") {
    return `/chat/${encodeURIComponent(data.conversation_id)}`;
  }
  if (typeof data.match_id === "string") return `/match/${encodeURIComponent(data.match_id)}`;
  return fallback;
};
