import { fireEvent, render, screen } from "@testing-library/react";
import { readFileSync } from "node:fs";
import { beforeEach, describe, expect, it, vi } from "vitest";
import { makeQueryBuilder, mockSupabaseClient } from "./helpers/mockSupabase";
import SelectItemDialog from "@/components/SelectItemDialog";
import { getConversations } from "@/services/messageService";
import { Capacitor } from "@capacitor/core";

const queryState = vi.hoisted(() => ({ stockFailed: false, items: [] as Array<{ id: string; name: string; market_value: number; category: string; item_images: [] }> }));
const navigate = vi.hoisted(() => vi.fn());

vi.mock("@/hooks/useAuth", () => ({ useAuth: () => ({ user: { id: "buyer" } }) }));
vi.mock("@/integrations/supabase/client", () => ({ supabase: mockSupabaseClient }));
vi.mock("react-router-dom", () => ({ useNavigate: () => navigate }));
vi.mock("@tanstack/react-query", () => ({
  useQuery: ({ queryKey }: { queryKey: string[] }) =>
    queryKey[0] === "my-active-items" ? { data: queryState.items, isLoading: false, isError: queryState.stockFailed } : { data: queryState.items.length },
}));
vi.mock("@/components/ui/drawer", () => ({
  Drawer: ({ children, repositionInputs }: any) => <div data-testid="proposal-drawer" data-reposition-inputs={String(repositionInputs)}>{children}</div>,
  DrawerContent: ({ children }: any) => <div>{children}</div>,
  DrawerHeader: ({ children }: any) => <div>{children}</div>,
  DrawerTitle: ({ children }: any) => <h2>{children}</h2>,
  DrawerFooter: ({ children }: any) => <div>{children}</div>,
}));

describe("cash-only offer flow", () => {
  beforeEach(() => { vi.clearAllMocks(); queryState.items = []; queryState.stockFailed = false; });

  it.each([true, false])("avoids duplicate viewport resizing on native=%s", (native) => {
    const platform = vi.spyOn(Capacitor, "isNativePlatform").mockReturnValue(native);
    render(<SelectItemDialog open onClose={vi.fn()} onConfirm={vi.fn()} />);
    expect(screen.getByTestId("proposal-drawer")).toHaveAttribute("data-reposition-inputs", String(!native));
    platform.mockRestore();
  });

  it("keeps the pending offer and its inputs locked until submission settles", () => {
    queryState.items = [{ id: "buyer-item", name: "Teclado", market_value: 5000, category: "Eletrônicos", item_images: [] }];
    const onClose = vi.fn();
    const onConfirm = vi.fn();
    const view = render(<SelectItemDialog open onClose={onClose} onConfirm={onConfirm} />);
    fireEvent.click(screen.getByRole("button", { name: "Oferecer dinheiro" }));
    view.rerender(<SelectItemDialog open loading onClose={onClose} onConfirm={onConfirm} />);
    expect(screen.getByRole("textbox", { name: "Valor da oferta em dinheiro" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Selecionar Teclado" })).toBeDisabled();
    expect(screen.getByRole("button", { name: "Oferecer dinheiro" })).toBeDisabled();
    fireEvent.click(screen.getByRole("button", { name: "Cancelar" }));
    expect(onClose).not.toHaveBeenCalled();
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it("lets a buyer with no items enter and submit money", () => {
    const onConfirm = vi.fn();
    render(<SelectItemDialog open onClose={vi.fn()} onConfirm={onConfirm} targetItemName="Colar" targetItemValue={5000} />);

    const submit = screen.getByRole("button", { name: "Enviar oferta em dinheiro" });
    expect(submit).toBeDisabled();
    fireEvent.change(screen.getByRole("textbox", { name: "Valor da oferta em dinheiro" }), { target: { value: "5000" } });
    expect(submit).toBeEnabled();
    fireEvent.click(submit);
    expect(onConfirm).toHaveBeenCalledWith([], 5000);
  });

  it("allows a valid cash-only offer if the inventory read fails", () => {
    queryState.stockFailed = true;
    const onConfirm = vi.fn();
    render(<SelectItemDialog open onClose={vi.fn()} onConfirm={onConfirm} targetItemValue={5000} />);

    expect(screen.getByRole("alert")).toHaveTextContent("Não foi possível carregar seu estoque.");
    fireEvent.change(screen.getByRole("textbox", { name: "Valor da oferta em dinheiro" }), { target: { value: "5000" } });
    const submit = screen.getByRole("button", { name: "Enviar oferta em dinheiro" });
    expect(submit).toBeEnabled();
    fireEvent.click(submit);
    expect(onConfirm).toHaveBeenCalledWith([], 5000);
  });

  it("blocks submission when selected items cannot be revalidated", () => {
    queryState.items = [{ id: "buyer-item", name: "Teclado", market_value: 5000, category: "Eletrônicos", item_images: [] }];
    const onConfirm = vi.fn();
    const props = { open: true, onClose: vi.fn(), onConfirm, targetItemValue: 5000 };
    const view = render(<SelectItemDialog {...props} />);
    fireEvent.click(screen.getByRole("button", { name: "Selecionar Teclado" }));
    expect(screen.getByRole("button", { name: "Enviar proposta" })).toBeEnabled();

    queryState.stockFailed = true;
    view.rerender(<SelectItemDialog {...props} />);
    const submit = screen.getByRole("button", { name: "Enviar proposta" });
    expect(submit).toBeDisabled();
    fireEvent.click(submit);
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it("distinguishes registering an item from cancelling the offer", () => {
    const onClose = vi.fn();
    render(<SelectItemDialog open onClose={onClose} onConfirm={vi.fn()} />);

    fireEvent.click(screen.getByRole("button", { name: "Cadastrar item" }));
    expect(onClose).toHaveBeenCalledWith("create-item");
    expect(navigate).toHaveBeenCalledWith("/novo-item");
  });

  it("blocks cash offers below the listing minimum", () => {
    const onConfirm = vi.fn();
    render(<SelectItemDialog open onClose={vi.fn()} onConfirm={onConfirm} targetItemName="Colar" targetItemValue={5000} targetMarginDown={10} />);
    fireEvent.change(screen.getByRole("textbox", { name: "Valor da oferta em dinheiro" }), { target: { value: "1000" } });
    expect(screen.getByRole("button", { name: /Valor mínimo/ })).toBeDisabled();
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it.each([[5000, 5751], [3333, 3833]])("blocks cash above the database ceiling for %i cents", (value, cash) => {
    const onConfirm = vi.fn();
    render(<SelectItemDialog open onClose={vi.fn()} onConfirm={onConfirm} targetItemValue={value} targetMarginUp={15} />);
    fireEvent.change(screen.getByRole("textbox", { name: "Valor da oferta em dinheiro" }), { target: { value: String(cash) } });
    const submit = screen.getByRole("button", { name: /Valor máximo/ });
    expect(submit).toBeDisabled();
    fireEvent.click(submit);
    expect(onConfirm).not.toHaveBeenCalled();
  });

  it.each([[10000, 11500], [3333, 3832]])("accepts the exact integer ceiling for %i cents", (value, cash) => {
    const onConfirm = vi.fn();
    render(<SelectItemDialog open onClose={vi.fn()} onConfirm={onConfirm} targetItemValue={value} targetMarginUp={15} />);
    fireEvent.change(screen.getByRole("textbox", { name: "Valor da oferta em dinheiro" }), { target: { value: String(cash) } });
    fireEvent.click(screen.getByRole("button", { name: "Enviar oferta em dinheiro" }));
    expect(onConfirm).toHaveBeenCalledWith([], cash);
  });

  it("allows a cash-only offer even when the buyer has an item", () => {
    queryState.items = [{ id: "buyer-item", name: "Teclado", market_value: 5000, category: "Eletrônicos", item_images: [] }];
    const onConfirm = vi.fn();
    render(<SelectItemDialog open onClose={vi.fn()} onConfirm={onConfirm} targetItemValue={5000} />);
    fireEvent.click(screen.getByRole("button", { name: "Oferecer dinheiro" }));
    fireEvent.change(screen.getByRole("textbox", { name: "Valor da oferta em dinheiro" }), { target: { value: "5000" } });
    fireEvent.click(screen.getByRole("button", { name: "Enviar oferta em dinheiro" }));
    expect(onConfirm).toHaveBeenCalledWith([], 5000);
  });

  it("preserves mixed item-and-money offers", () => {
    queryState.items = [{ id: "buyer-item", name: "Teclado", market_value: 3000, category: "Eletrônicos", item_images: [] }];
    const onConfirm = vi.fn();
    render(<SelectItemDialog open onClose={vi.fn()} onConfirm={onConfirm} targetItemValue={5000} />);
    fireEvent.click(screen.getByRole("button", { name: /Teclado/ }));
    fireEvent.click(screen.getByRole("button", { name: "Completar com dinheiro" }));
    fireEvent.change(screen.getByRole("textbox", { name: "Valor da oferta em dinheiro" }), { target: { value: "2000" } });
    fireEvent.click(screen.getByRole("button", { name: "Enviar proposta" }));
    expect(onConfirm).toHaveBeenCalledWith(["buyer-item"], 2000);
  });

  it("keeps the listed product visible in chat for both buyer and seller", async () => {
    mockSupabaseClient.rpc.mockImplementation(() => makeQueryBuilder([{
      id:"chat", cash_only:true, cash_amount_cents:5000,
      other_item:{name:"Colar",market_value:5000,image_url:"photo"},
      my_item:{name:"Item"},
    }]));

    for (const userId of ["buyer", "seller"]) {
      const [conversation] = await getConversations(userId, "all");
      expect(conversation.cash_only).toBe(true);
      expect(conversation.other_item.name).toBe("Colar");
      expect(conversation.other_item.image_url).toBe("photo");
      expect(conversation.my_item.name).toContain("R$");
    }
  });

  it("keeps the database invariant and nullable reader in the migration", () => {
    const sql = readFileSync("supabase/migrations/20260922150000_cash_only_proposals.sql", "utf8");
    expect(sql).toContain("item_a_id DROP NOT NULL");
    expect(sql).toContain("item_a_id IS NOT NULL OR (cash_amount_cents > 0");
    expect(sql).toContain("cardinality(_ids) = 0 AND _cash = 0");
    expect(sql).toContain("LEFT JOIN item_json ia ON ia.id = m.item_a_id");
    expect(sql).toContain("matches_one_open_cash_offer_per_buyer_item");
    expect(sql).toContain("cash_payer_user_id IS NOT DISTINCT FROM user_a_id");
    expect(sql).toContain("array_remove(ARRAY[NEW.item_a_id, NEW.item_b_id], NULL)");
    expect(sql).toContain("Você recebeu uma oferta em dinheiro");
  });
});
