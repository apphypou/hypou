import { getTradeRange } from "@/lib/tradeRange";
import { Capacitor } from "@capacitor/core";
import QuantityField from "@/components/QuantityField";
import { availableStock, validQuantity, type ItemQuantities } from "@/lib/inventory";
import { useEffect, useRef, useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { supabase } from "@/integrations/supabase/client";
import { useAuth } from "@/hooks/useAuth";
import { CircleNotch as Loader2, Package, Plus, Check, Money as Banknote } from "@phosphor-icons/react";
import { useNavigate } from "react-router-dom";
import {
  Drawer,
  DrawerContent,
  DrawerHeader,
  DrawerTitle,
  DrawerFooter,
} from "@/components/ui/drawer";
import { Button } from "@/components/ui/button";
import { formatValue } from "@/lib/utils";
import { cdnThumb } from "@/lib/imageUrl";

const MAX_ITEMS = 3;

interface SelectItemDialogProps {
  open: boolean;
  onClose: (reason?: "create-item") => void;
  onConfirm: (myItemIds: string[], cashAmountCents?: number, quantities?: ItemQuantities) => void;
  targetItemName?: string;
  targetItemValue?: number;
  targetMarginUp?: number;
  targetMarginDown?: number;
  loading?: boolean;
}

const SelectItemDialog = ({
  open,
  onClose,
  onConfirm,
  targetItemName,
  targetItemValue,
  targetMarginUp = 15,
  targetMarginDown = 10,
  loading,
}: SelectItemDialogProps) => {
  const { user } = useAuth();
  const navigate = useNavigate();
  const [selectedIds, setSelectedIds] = useState<string[]>([]);
  const [quantities, setQuantities] = useState<ItemQuantities>({});
  const [cashEnabled, setCashEnabled] = useState(false);
  const [cashInput, setCashInput] = useState("");
  const cashInputRef = useRef<HTMLInputElement>(null);

  useEffect(() => {
    if (!open) {
      setSelectedIds([]);
      setQuantities({});
      setCashEnabled(false);
      setCashInput("");
    }
  }, [open]);

  const { data: myItems = [], isLoading, isError, refetch } = useQuery({
    queryKey: ["my-active-items", user?.id],
    queryFn: async () => {
      const { data, error } = await supabase
        .from("items")
        .select("id, name, market_value, stock_quantity, reserved_quantity, available_quantity, category, item_images (image_url, position)")
        .eq("user_id", user!.id)
        .eq("status", "active").gt("available_quantity", 0)
        .order("created_at", { ascending: false }).abortSignal(AbortSignal.timeout(8000));
      if (error) throw error;
      return data || [];
    },
    retry: false,
    enabled: !!user && open,
  });

  const { data: totalItemCount = 0 } = useQuery({
    queryKey: ["user-total-items", user?.id],
    queryFn: async () => {
      const { count, error } = await supabase
        .from("items")
        .select("id", { count: "exact", head: true })
        .eq("user_id", user!.id);
      if (error) throw error;
      return count || 0;
    },
    retry: false,
    enabled: !!user && open,
  });

  const isFirstTime = totalItemCount === 0 && myItems.length === 0;

  const toggle = (id: string) => {
    setQuantities((prev) => ({ ...prev, [id]: 1 }));
    setSelectedIds((prev) => {
      if (prev.includes(id)) return prev.filter((x) => x !== id);
      if (prev.length >= MAX_ITEMS) return prev;
      return [...prev, id];
    });
  };

  const sum = selectedIds.reduce((acc, id) => {
    const it = myItems.find((m: any) => m.id === id);
    return acc + (it?.market_value || 0) * (quantities[id] ?? 1);
  }, 0);
  const cashAmountCents = parseInt(cashInput.replace(/\D/g, "") || "0", 10);
  const offeringCash = cashEnabled || (!isLoading && myItems.length === 0);
  const offerTotal = sum + (offeringCash ? cashAmountCents : 0);

  const { min: targetMin, max: targetMax } = getTradeRange(targetItemValue || 0, targetMarginDown, targetMarginUp);
  const rangeStatus: "ok" | "low" | "high" | null = !targetItemValue || offerTotal === 0
    ? null
    : offerTotal < targetMin
      ? "low"
      : offerTotal > targetMax
        ? "high"
        : "ok";

  const outOfRange = rangeStatus === "low" || rangeStatus === "high";

  const invalidQuantities = selectedIds.some(id => {
    const item = myItems.find(m => m.id === id);
    return !item || !validQuantity(quantities[id] ?? 1) || (quantities[id] ?? 1) > availableStock(item);
  });
  const selectedUnits = selectedIds.reduce((count,id) => count+(quantities[id] ?? 1),0);
  const canSubmit = !loading && !outOfRange && !invalidQuantities &&
    (selectedIds.length > 0 ? !isError : offeringCash && cashAmountCents > 0);

  const handleConfirm = () => {
    if (!canSubmit) return;
    const chosen = Object.fromEntries(selectedIds.map(id => [id, quantities[id] ?? 1]));
    const cash = offeringCash ? cashAmountCents : 0;
    if (selectedIds.some(id => chosen[id] > 1)) onConfirm(selectedIds, cash, chosen);
    else onConfirm(selectedIds, cash);
  };

  const handleCashChange = (value: string) => {
    const digits = value.replace(/\D/g, "").slice(0, 9);
    setCashInput(digits ? formatValue(parseInt(digits, 10)) : "");
  };

  return (
    <Drawer open={open} onOpenChange={(v) => !v && !loading && onClose()} dismissible={!loading} shouldScaleBackground={false} repositionInputs={!Capacitor.isNativePlatform()}>
      <DrawerContent className="proposal-drawer max-h-[88dvh] overflow-y-auto overscroll-contain">
        <DrawerHeader className="text-center pb-2">
          <DrawerTitle className="text-lg font-bold text-foreground">
            Você curtiu! Monte sua oferta
          </DrawerTitle>
          {targetItemName ? (
            <div className="mt-1 space-y-0.5">
              <p className="text-xs text-muted-foreground">
                Ofereça dinheiro, até {MAX_ITEMS} itens, ou combine os dois por
              </p>
              <p className="text-sm font-bold text-primary">
                {targetItemName}
                {targetItemValue ? <> · {formatValue(targetItemValue)}</> : null}
              </p>
            </div>
          ) : (
            <p className="text-xs text-muted-foreground mt-1">
              Ofereça dinheiro ou selecione até {MAX_ITEMS} itens.
            </p>
          )}
        </DrawerHeader>

        <div className="proposal-item-list px-4 pb-2 overflow-y-auto max-h-[48vh] no-scrollbar">
          {isLoading ? (
            <div className="flex items-center justify-center py-12">
              <Loader2 className="h-6 w-6 animate-spin text-primary" />
            </div>
          ) : isError ? (
            <div role="alert" className="p-4 text-center"><p>Não foi possível carregar seu estoque.</p><Button variant="outline" onClick={() => void refetch()}>Tentar novamente</Button></div>
          ) : myItems.length === 0 ? (
            <div className="flex flex-col items-center justify-center py-5 px-6 text-center">
              <div className="h-14 w-14 rounded-2xl bg-secondary flex items-center justify-center mb-5">
                {isFirstTime ? (
                  <Banknote weight="duotone" className="h-7 w-7 text-foreground/70" />
                ) : (
                  <Package weight="duotone" className="h-7 w-7 text-foreground/70" />
                )}
              </div>
              <h3 className="text-foreground font-bold text-lg leading-tight mb-2">
                {isFirstTime ? "Ofereça dinheiro ou cadastre um item" : "Nenhum item ativo"}
              </h3>
              <p className="text-muted-foreground text-sm leading-relaxed max-w-[260px] mb-6">
                {isFirstTime
                  ? "Você não precisa cadastrar um item para fazer uma oferta em dinheiro."
                  : "Faça uma oferta em dinheiro ou cadastre outro item para trocar."}
              </p>
              <Button
                disabled={loading}
                onClick={() => { onClose("create-item"); navigate("/novo-item"); }}
                className="app-button-secondary"
              >
                <Plus className="h-4 w-4 mr-1.5" />
                Cadastrar item
              </Button>
            </div>
          ) : (
            <div className="flex flex-col gap-2">
              {myItems.map((item: any) => {
                const image = (item.item_images as any[])
                  ?.sort((a: any, b: any) => a.position - b.position)?.[0]?.image_url;
                const idx = selectedIds.indexOf(item.id);
                const isSelected = idx >= 0;
                const disabled = loading || (!isSelected && selectedIds.length >= MAX_ITEMS);

                return (
                  <div key={item.id}>
                  <button
                    type="button"
                    aria-pressed={isSelected}
                    aria-label={`Selecionar ${item.name}`}
                    onClick={() => toggle(item.id)}
                    disabled={disabled}
                    className={`w-full flex items-center gap-3 p-3 rounded-xl border transition-colors text-left ${
                      isSelected
                        ? "border-primary bg-primary/10 ring-1 ring-primary/30"
                        : disabled
                          ? "border-foreground/5 bg-card opacity-40"
                          : "border-foreground/10 bg-card hover:border-foreground/20"
                    }`}
                  >
                    <div className="h-14 w-14 rounded-lg overflow-hidden bg-muted flex-shrink-0 relative">
                      {image ? (
                        <img src={cdnThumb(image)} alt={item.name} className="h-full w-full object-cover" />
                      ) : (
                        <div className="h-full w-full flex items-center justify-center text-lg">📦</div>
                      )}
                      {isSelected && (
                        <div className="absolute top-1 left-1 h-5 w-5 rounded-full bg-primary text-primary-foreground text-xs font-bold flex items-center justify-center">
                          {idx + 1}
                        </div>
                      )}
                    </div>
                    <div className="flex-1 min-w-0">
                      <p className="text-foreground font-semibold text-sm truncate">{item.name}</p>
                      <p className="text-foreground text-xs font-semibold">{formatValue(item.market_value)} por unidade</p>
                      <p className="text-muted-foreground text-xs">{availableStock(item)} {availableStock(item) === 1 ? "disponível" : "disponíveis"}</p>
                    </div>
                    <div className={`h-5 w-5 rounded-full border-2 flex items-center justify-center flex-shrink-0 transition-all ${
                      isSelected ? "border-primary bg-primary" : "border-foreground/20"
                    }`}>
                      {isSelected && <Check weight="bold" className="h-3 w-3 text-primary-foreground" />}
                    </div>
                  </button>
                  {isSelected && availableStock(item) > 1 && <div className="px-3 pb-3 pt-2"><QuantityField label={`Quantidade de ${item.name}`} value={quantities[item.id] ?? 1} max={availableStock(item)} disabled={loading} onChange={(value) => setQuantities(prev => ({ ...prev, [item.id]: value }))} description={`${availableStock(item)} unidades disponíveis. Você oferece ${formatValue((quantities[item.id] || 0) * item.market_value)} neste item.`} /></div>}
                  </div>
                );
              })}
            </div>
          )}
        </div>

        {!isLoading && (
          <DrawerFooter className="pt-2 gap-2">
            {offerTotal > 0 && (
              <div className="flex items-center justify-between rounded-xl bg-card border border-foreground/10 px-4 py-2.5">
                <div>
                  <p className="text-xs text-muted-foreground font-medium">
                    Sua oferta{selectedIds.length > 0 ? ` (${selectedUnits} ${selectedUnits === 1 ? "unidade" : "unidades"})` : " em dinheiro"}
                  </p>
                  <p className={`font-bold text-base ${rangeStatus === "low" ? "text-pink" : "text-foreground"}`}>
                    {formatValue(offerTotal)}
                  </p>
                  {selectedIds.length > 0 && offeringCash && cashAmountCents > 0 && (
                    <p className="text-xs text-muted-foreground">
                      Itens {formatValue(sum)} + dinheiro {formatValue(cashAmountCents)}
                    </p>
                  )}
                </div>
                {rangeStatus && (
                  <span className={`text-xs font-medium px-2.5 py-1 rounded-full ${
                    rangeStatus === "ok"
                      ? "bg-success/15 text-success"
                      : rangeStatus === "low"
                        ? "bg-pink/15 text-pink"
                        : "bg-warning/15 text-warning"
                  }`}>
                    {rangeStatus === "ok" ? "Dentro da faixa" : rangeStatus === "low" ? "Abaixo do mínimo" : "Acima"}
                  </span>
                )}
              </div>
            )}
            {rangeStatus === "low" && (
              <div className="proposal-range-warning rounded-xl bg-pink/10 border border-pink/30 px-4 py-3">
                <p className="text-pink text-xs font-bold leading-relaxed">
                  Faltam {formatValue(Math.max(0, targetMin - offerTotal))} para atingir o valor mínimo aceito ({formatValue(targetMin)}).
                </p>
                <p className="text-pink/90 text-xs mt-1 leading-relaxed">
                  Adicione outro item ou aumente o valor em dinheiro.
                </p>
              </div>
            )}
            {rangeStatus === "high" && (
              <p role="alert" className="px-4 text-xs text-warning leading-relaxed">
                O máximo aceito é {formatValue(targetMax)}. Diminua a quantidade, remova um item ou reduza o valor em dinheiro.
              </p>
            )}
            <div className="rounded-xl border border-foreground/10 bg-card px-4 py-3">
              {myItems.length > 0 && (
                <button
                  type="button"
                  disabled={loading}
                  onClick={() => setCashEnabled((value) => !value)}
                  aria-pressed={cashEnabled}
                  className="flex min-h-11 w-full items-center justify-between gap-3 text-left"
                >
                  <span className="flex items-center gap-2 text-sm font-bold text-foreground">
                    <Banknote className="h-4 w-4 text-primary" />
                    {selectedIds.length > 0 ? "Completar com dinheiro" : "Oferecer dinheiro"}
                  </span>
                  <span className={`h-5 w-9 rounded-full p-0.5 transition-colors ${cashEnabled ? "bg-primary" : "bg-foreground/15"}`}>
                    <span className={`block h-4 w-4 rounded-full bg-background transition-transform ${cashEnabled ? "translate-x-4" : ""}`} />
                  </span>
                </button>
              )}
              {myItems.length === 0 && (
                <p className="flex items-center gap-2 text-sm font-bold text-foreground">
                  <Banknote className="h-4 w-4 text-primary" /> Oferta em dinheiro
                </p>
              )}
              {offeringCash && (
                <div className="mt-3 space-y-2">
                  <input
                    ref={cashInputRef}
                    inputMode="numeric"
                    disabled={loading}
                    aria-label="Valor da oferta em dinheiro"
                    value={cashInput}
                    onChange={(event) => handleCashChange(event.target.value)}
                    placeholder="R$ 0,00"
                    className="app-field text-[16px] font-semibold"
                  />
                  <p className="proposal-cash-note text-xs leading-relaxed text-muted-foreground">
                    O Hypou não processa pagamentos. Esse valor fica registrado como combinado entre vocês.
                  </p>
                </div>
              )}
            </div>
            <Button
              onClick={handleConfirm}
              disabled={!canSubmit}
              className="app-button-primary w-full"
              aria-busy={loading}
            >
              {loading ? (
                <><Loader2 className="h-5 w-5 animate-spin" /> Enviando proposta…</>
              ) : rangeStatus === "low" ? (
                `Valor mínimo: ${formatValue(targetMin)}`
              ) : rangeStatus === "high" ? (
                `Valor máximo: ${formatValue(targetMax)}`
              ) : (
                selectedIds.length === 0 ? "Enviar oferta em dinheiro" : `Enviar proposta${selectedIds.length > 1 ? ` (${selectedIds.length} itens)` : ""}`
              )}
            </Button>
            <Button variant="ghost" disabled={loading} onClick={() => onClose()} className="min-h-11 text-foreground/70">
              Cancelar
            </Button>
          </DrawerFooter>
        )}
      </DrawerContent>
    </Drawer>
  );
};

export default SelectItemDialog;
