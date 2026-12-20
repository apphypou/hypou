import { expect, it, vi } from "vitest";
import { subscribeToMessages } from "@/services/messageService";

const { channel, removeChannel } = vi.hoisted(() => ({
  channel: { on: vi.fn().mockReturnThis(), subscribe: vi.fn().mockReturnThis() },
  removeChannel: vi.fn(),
}));

vi.mock("@/integrations/supabase/client", () => ({
  supabase: { channel: () => channel, removeChannel },
}));

it("reconciles history on the first successful join and after reconnecting", () => {
  const sync = vi.fn();
  const dispose = subscribeToMessages("conversation", vi.fn(), sync);
  const onStatus = channel.subscribe.mock.lastCall?.[0];
  onStatus("TIMED_OUT");
  expect(sync).not.toHaveBeenCalled();
  onStatus("SUBSCRIBED");
  expect(sync).toHaveBeenCalledOnce();
  onStatus("CHANNEL_ERROR");
  expect(sync).toHaveBeenCalledOnce();
  onStatus("SUBSCRIBED");
  expect(sync).toHaveBeenCalledTimes(2);
  dispose();
  expect(removeChannel).toHaveBeenCalledExactlyOnceWith(channel);
});
