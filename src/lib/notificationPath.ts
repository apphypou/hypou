export const notificationPath = (notification: { type?: string; data?: Record<string, unknown> }) => {
  const data = notification.data || {};
  if (notification.type === "wishlist_item" && typeof data.item_id === "string") {
    return `/explorar?item=${encodeURIComponent(data.item_id)}`;
  }
  if ((notification.type === "message" || notification.type === "missed_call") && typeof data.conversation_id === "string") {
    return `/chat/${encodeURIComponent(data.conversation_id)}`;
  }
  if (typeof data.match_id === "string") return `/match/${encodeURIComponent(data.match_id)}`;
  return "/partidas";
};
