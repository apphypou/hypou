import { cleanup, render, screen } from "@testing-library/react";
import { MemoryRouter } from "react-router-dom";
import { afterEach, expect, it, vi } from "vitest";
import { ChatHeader } from "@/pages/Conversa/ChatHeader";
import { MessageList } from "@/pages/Conversa/MessageList";

afterEach(cleanup);
it("names the chat navigation and safety menu for screen readers", () => {
  render(<MemoryRouter><ChatHeader details={{ other_user_id: "other", other_user: { display_name: "Ana QA", avatar_url: null } }} callingKind={null} onStartCall={vi.fn()} onOpenReport={vi.fn()} onOpenBlock={vi.fn()} /></MemoryRouter>);
  expect(screen.getByRole("button", { name: "Voltar" })).toBeInTheDocument();
  expect(screen.getByRole("button", { name: "Opções da conversa" })).toHaveAttribute("aria-haspopup", "menu");
});
it("uses the readable secondary text token for received-message timestamps", () => {
  const created = "2026-10-23T12:00:00Z";
  render(<MessageList messages={[{ id: "m", conversation_id: "c", sender_id: "other", content: "Teste", message_type: "text", media_url: null, read_at: null, created_at: created }]} isLoading={false} currentUserId="me" />);
  const time = new Date(created).toLocaleTimeString("pt-BR", { hour: "2-digit", minute: "2-digit" });
  expect(screen.getByText(time)).toHaveClass("text-muted-foreground");
});
