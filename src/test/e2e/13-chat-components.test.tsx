/**
 * E2E #13 — Chat & Match REAL component rendering
 * Validates that the actual UI components render the correct user-facing output
 * across the trade lifecycle (proposal → accepted → completed → rejected).
 */
import { describe, it, expect, vi, beforeEach } from "vitest";
import { act, screen, fireEvent, waitFor } from "@testing-library/react";
import { renderWithProviders } from "../helpers/renderWithProviders";
import TradeContextCard from "@/components/TradeContextCard";
import RatingDialog from "@/components/RatingDialog";

const { saveSurvey, saveRating } = vi.hoisted(() => ({
  saveSurvey: vi.fn(), saveRating: vi.fn().mockResolvedValue({ error: null }),
}));

// Mock supabase used by RatingDialog
vi.mock("@/integrations/supabase/client", () => ({
  supabase: {
    from: (table: string) => {
      if (table === "matches") {
        const query = {
          eq: () => query,
          maybeSingle: () =>
            Promise.resolve({
              data: { status: "completed", user_a_id: "u1", user_b_id: "u2" },
              error: null,
            }),
        };
        return { select: () => query };
      }

      if (table === "nps_responses") return { insert: saveSurvey };
      if (table === "ratings") {
        return { insert: () => ({ abortSignal: saveRating }) };
      }
      return {
        insert: () => Promise.resolve({ error: null }),
      };
    },
  },
}));

vi.mock("@/hooks/use-toast", () => ({
  useToast: () => ({ toast: vi.fn() }),
}));

const myItem = {
  name: "Bicicleta",
  item_images: [{ image_url: "https://x/a.jpg", position: 0 }],
};
const otherItem = {
  name: "Skate",
  item_images: [{ image_url: "https://x/b.jpg", position: 0 }],
};

describe("TradeContextCard — real component", () => {
  it("01 renderiza nomes dos dois itens", () => {
    renderWithProviders(<TradeContextCard myItem={myItem} otherItem={otherItem} matchStatus="accepted" />);
    expect(screen.getByText("Bicicleta")).toBeInTheDocument();
    expect(screen.getByText("Skate")).toBeInTheDocument();
  });

  it("02 mostra status 'Em negociação' quando accepted", () => {
    renderWithProviders(<TradeContextCard myItem={myItem} otherItem={otherItem} matchStatus="accepted" />);
    expect(screen.getByText(/Em negociação/i)).toBeInTheDocument();
  });

  it("03 mostra status 'Troca concluída' quando completed", () => {
    renderWithProviders(<TradeContextCard myItem={myItem} otherItem={otherItem} matchStatus="completed" />);
    expect(screen.getByText(/Troca concluída/i)).toBeInTheDocument();
  });

  it("04 mostra status 'Troca não realizada' quando rejected", () => {
    renderWithProviders(<TradeContextCard myItem={myItem} otherItem={otherItem} matchStatus="rejected" />);
    expect(screen.getByText(/Troca não realizada/i)).toBeInTheDocument();
  });

  it("05 mostra 'Pendente' quando proposal", () => {
    renderWithProviders(<TradeContextCard myItem={myItem} otherItem={otherItem} matchStatus="proposal" />);
    expect(screen.getByText(/Pendente/i)).toBeInTheDocument();
  });

  it("06 mostra o estado de negociação cancelada", () => {
    renderWithProviders(<TradeContextCard myItem={myItem} otherItem={otherItem} matchStatus="cancelled" />);
    expect(screen.getByText(/Negociação cancelada/i)).toBeInTheDocument();
  });

  it("07 cai para 'Meu item' se myItem ausente", () => {
    renderWithProviders(<TradeContextCard myItem={null} otherItem={otherItem} matchStatus="accepted" />);
    expect(screen.getByText("Meu item")).toBeInTheDocument();
  });

  it("08 renderiza imagem do meu item", () => {
    const { container } = renderWithProviders(
      <TradeContextCard myItem={myItem} otherItem={otherItem} matchStatus="accepted" />
    );
    const imgs = container.querySelectorAll("img");
    expect(imgs.length).toBe(2);
    expect(imgs[0].getAttribute("src")).toBe("https://x/a.jpg");
  });

  it("09 ordena imagens por position e usa a primeira", () => {
    const item = {
      name: "X",
      item_images: [
        { image_url: "https://x/2.jpg", position: 1 },
        { image_url: "https://x/1.jpg", position: 0 },
      ],
    };
    const { container } = renderWithProviders(
      <TradeContextCard myItem={item} otherItem={otherItem} matchStatus="accepted" />
    );
    expect(container.querySelector("img")?.getAttribute("src")).toBe("https://x/1.jpg");
  });
});

describe("RatingDialog — real component", () => {
  beforeEach(() => vi.clearAllMocks());

  const baseProps = {
    open: true,
    onClose: vi.fn(),
    matchId: "m1",
    raterId: "u1",
    ratedId: "u2",
    ratedName: "Alice",
  };

  it("09 não renderiza quando open=false", () => {
    renderWithProviders(<RatingDialog {...baseProps} open={false} />);
    expect(screen.queryByText(/Avaliar Troca/i)).not.toBeInTheDocument();
  });

  it("10 renderiza título e nome do avaliado", () => {
    renderWithProviders(<RatingDialog {...baseProps} />);
    expect(screen.getByText(/Avaliar Troca/i)).toBeInTheDocument();
    expect(screen.getByText(/Alice/)).toBeInTheDocument();
  });

  it("11 botão Enviar começa desabilitado", () => {
    renderWithProviders(<RatingDialog {...baseProps} />);
    const send = screen.getByRole("button", { name: /Enviar/i });
    expect(send).toBeDisabled();
  });

  it("12 habilita Enviar após selecionar estrela", () => {
    renderWithProviders(<RatingDialog {...baseProps} />);
    const stars = screen.getAllByRole("button").filter((b) => b.querySelector("svg"));
    // Click on the 5th star button
    fireEvent.click(stars[4]);
    expect(screen.getByRole("button", { name: /Enviar/i })).not.toBeDisabled();
  });

  it("13 botão Pular invoca onClose", () => {
    const onClose = vi.fn();
    renderWithProviders(<RatingDialog {...baseProps} onClose={onClose} />);
    fireEvent.click(screen.getByRole("button", { name: /Pular/i }));
    expect(onClose).toHaveBeenCalled();
  });

  it("14 limita comentário a 300 chars (maxLength)", () => {
    renderWithProviders(<RatingDialog {...baseProps} />);
    const ta = screen.getByPlaceholderText(/Comentário/i) as HTMLTextAreaElement;
    expect(ta.maxLength).toBe(300);
  });

  it("15 envia avaliação ao clicar em Enviar com nota", async () => {
    const onClose = vi.fn();
    renderWithProviders(<RatingDialog {...baseProps} onClose={onClose} />);
    const stars = screen.getAllByRole("button").filter((b) => b.querySelector("svg"));
    fireEvent.click(stars[3]);
    fireEvent.click(screen.getByRole("button", { name: /Enviar/i }));
    await waitFor(() => expect(onClose).toHaveBeenCalled());
  });
  it("confirms the trade rating before the optional survey completes", async () => {
    let finishSurvey!: (value: { error: null }) => void;
    const pendingSurvey = new Promise<{ error: null }>(resolve => { finishSurvey = resolve; });
    saveSurvey.mockReturnValueOnce(Object.assign(pendingSurvey, { abortSignal: () => pendingSurvey }));
    const onClose = vi.fn();
    renderWithProviders(<RatingDialog {...baseProps} onClose={onClose} />);
    fireEvent.click(screen.getByRole("button", { name: "4 estrelas" }));
    fireEvent.click(screen.getByRole("button", { name: "8" }));
    fireEvent.click(screen.getByRole("button", { name: "Enviar" }));

    try {
      await waitFor(() => expect(saveSurvey).toHaveBeenCalledOnce());
      expect(onClose).toHaveBeenCalledOnce();
    } finally {
      finishSurvey({ error: null });
    }
  });

  it("opens a clean form after skipping an evaluation", () => {
    const view = renderWithProviders(<RatingDialog {...baseProps} />);
    fireEvent.click(screen.getByRole("button", { name: "4 estrelas" }));
    fireEvent.click(screen.getByRole("button", { name: "8" }));
    fireEvent.change(screen.getByPlaceholderText(/Comentário/i), { target: { value: "rascunho" } });

    view.rerender(<RatingDialog {...baseProps} open={false} />);
    view.rerender(<RatingDialog {...baseProps} />);

    expect(screen.getByRole("button", { name: "Enviar" })).toBeDisabled();
    expect(screen.getByPlaceholderText(/Comentário/i)).toHaveValue("");
    expect(screen.getByRole("button", { name: "8" })).toHaveAttribute("aria-pressed", "false");
  });

  it("does not copy a draft when an open dialog changes trade", () => {
    const view = renderWithProviders(<RatingDialog {...baseProps} />);
    fireEvent.click(screen.getByRole("button", { name: "4 estrelas" }));
    fireEvent.change(screen.getByPlaceholderText(/Comentário/i), { target: { value: "comentário da Alice" } });

    view.rerender(<RatingDialog {...baseProps} matchId="m2" ratedName="Bia" />);

    expect(screen.getByText(/experiência com Bia/)).toBeInTheDocument();
    expect(screen.getByRole("button", { name: "Enviar" })).toBeDisabled();
    expect(screen.getByPlaceholderText(/Comentário/i)).toHaveValue("");
  });

  it("does not close a newer form when an earlier submission finishes", async () => {
    let finishRating!: (value: { error: null }) => void;
    saveRating.mockReturnValueOnce(new Promise(resolve => { finishRating = resolve; }));
    const onClose = vi.fn();
    const view = renderWithProviders(<RatingDialog {...baseProps} onClose={onClose} />);
    fireEvent.click(screen.getByRole("button", { name: "4 estrelas" }));
    fireEvent.click(screen.getByRole("button", { name: "Enviar" }));
    await waitFor(() => expect(saveRating).toHaveBeenCalledOnce());

    view.rerender(<RatingDialog {...baseProps} matchId="m2" ratedName="Bia" onClose={onClose} />);
    await act(async () => finishRating({ error: null }));

    expect(onClose).not.toHaveBeenCalled();
    expect(screen.getByText(/experiência com Bia/)).toBeInTheDocument();
  });

});

describe("Trade flow integration — status labels match service contract", () => {
  const labels: Record<string, RegExp> = {
    proposal: /Pendente/i,
    accepted: /Em negociação/i,
    completed: /Troca concluída/i,
    cancelled: /Negociação cancelada/i,
    rejected: /Troca não realizada/i,
  };

  Object.entries(labels).forEach(([status, rx], i) => {
    it(`16.${i + 1} status='${status}' renderiza label correto`, () => {
      renderWithProviders(
        <TradeContextCard myItem={myItem} otherItem={otherItem} matchStatus={status} />
      );
      expect(screen.getByText(rx)).toBeInTheDocument();
    });
  });
});
