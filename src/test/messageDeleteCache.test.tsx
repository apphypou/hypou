import type { ReactNode } from "react";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import { act, renderHook } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { useDeleteMessage } from "@/hooks/useMessages";

const remove = vi.hoisted(() => vi.fn());
vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "alice" } }) }));
vi.mock("@/services/messageService", () => ({ deleteMessage: remove }));

it("redacts the acknowledged deletion even when the history refresh fails", async () => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } });
  const wrapper = ({ children }: { children: ReactNode }) => <QueryClientProvider client={client}>{children}</QueryClientProvider>;
  const key = ["messages", "alice", "chat"];
  const message = { id: "first", content: "Sensitive text", message_type: "image", media_url: "private-photo" };
  const otherMessage = { id: "second", content: "Keep this" };
  client.setQueryData(key, { pages: [[message], [otherMessage]], pageParams: [null, "older"] });
  client.setQueryDefaults(key, { queryFn: async () => { throw new Error("offline"); } });
  const view = renderHook(() => useDeleteMessage(), { wrapper });
  remove.mockResolvedValueOnce(undefined);

  await act(() => view.result.current.mutateAsync({ messageId: message.id, conversationId: "chat" }));
  await client.refetchQueries({ queryKey: key, type: "all" });

  expect(client.getQueryState(key)?.status).toBe("error");
  expect(client.getQueryData(key)).toEqual({
    pages: [[expect.objectContaining({ id: "first", content: "", media_url: null, message_type: "text", deleted_at: expect.any(String) })], [otherMessage]],
    pageParams: [null, "older"],
  });
});
