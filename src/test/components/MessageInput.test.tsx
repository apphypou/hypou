import { render, screen } from "@testing-library/react";
import { expect, it, vi } from "vitest";
import { MessageInput } from "@/pages/Conversa/MessageInput";

it("caps chat text at the server's 4000-character limit", () => {
  const noop = vi.fn();

  render(
    <MessageInput
      text=""
      setText={noop}
      onSend={noop}
      sending={false}
      uploading={false}
      isRecording={false}
      isRecordingLocked={false}
      showAttachMenu={false}
      setShowAttachMenu={noop}
      onStartRecording={noop}
      onStopRecording={noop}
      onLockRecording={noop}
      onFileSelect={noop}
    />,
  );

  expect(screen.getByPlaceholderText("Digite sua mensagem...")).toHaveProperty("maxLength", 4000);
});
