import { tradeItemLabel } from "@/lib/inventory";
import { useState } from "react";
import { ArrowsLeftRight as ArrowLeftRight, Money as Banknote } from "@phosphor-icons/react";
import ItemPreviewDialog from "@/components/ItemPreviewDialog";
import { cdnThumb } from "@/lib/imageUrl";
import { formatValue } from "@/lib/utils";

interface TradeItem {
  id?: string;
  name: string;
  quantity?: number;
  item_images?: { image_url: string; position: number }[];
}

interface TradeContextCardProps {
  myItem: TradeItem | null;
  otherItem: TradeItem | null;
  matchStatus: string;
  cashAmountCents?: number;
  cashPayerLabel?: string;
  cashOnly?: boolean;
}

const statusConfig: Record<string, { label: string; className: string }> = {
  proposal: { label: "Pendente", className: "bg-primary/10 text-primary border-primary/20" },
  accepted: { label: "Em negociação", className: "bg-primary/10 text-primary border-primary/20" },
  completed: { label: "Troca concluída", className: "bg-success/10 text-success border-success/20" },
  rejected: { label: "Troca não realizada", className: "bg-pink/10 text-pink border-pink/20" },
  cancelled: { label: "Negociação cancelada", className: "bg-pink/10 text-pink border-pink/20" },
};

const getItemImage = (item: TradeItem | null) => {
  if (!item?.item_images?.length) return null;
  const sorted = [...item.item_images].sort((a, b) => a.position - b.position);
  return sorted[0]?.image_url;
};

const TradeContextCard = ({ myItem, otherItem, matchStatus, cashAmountCents = 0, cashPayerLabel = "Complemento", cashOnly = false }: TradeContextCardProps) => {
  const [previewId, setPreviewId] = useState<string | null>(null);
  const status = statusConfig[matchStatus] || statusConfig.proposal;
  const myImg = getItemImage(myItem);
  const otherImg = getItemImage(otherItem);

  const openItem = (item: TradeItem | null) => {
    if (item?.id) setPreviewId(item.id);
  };

  return (
    <>
    <div className="border-b border-foreground/5 bg-card/50 shrink-0">
      <div className="flex items-center gap-3 px-4 py-3">
        {/* My item */}
        <button
          type="button"
          onClick={() => openItem(myItem)}
          disabled={!myItem?.id}
          className="flex min-h-11 flex-1 items-center gap-2 min-w-0 rounded-lg -mx-1 px-1 py-0.5 transition-colors hover:bg-foreground/5 active:bg-foreground/10 disabled:opacity-100 disabled:cursor-default text-left"
        >
          {cashOnly ? (
            <div className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg border border-primary/20 bg-primary/10"><Banknote className="h-5 w-5 text-primary" /></div>
          ) : myImg ? (
            <img src={cdnThumb(myImg)} alt="" className="h-10 w-10 rounded-lg object-cover border border-foreground/10 shrink-0" />
          ) : (
            <div className="h-10 w-10 rounded-lg bg-muted border border-foreground/10 shrink-0" />
          )}
          <span className="text-xs font-semibold text-foreground truncate">{cashOnly ? `${cashPayerLabel}: ${formatValue(cashAmountCents)}` : myItem ? tradeItemLabel(myItem) : "Meu item"}</span>
        </button>

        {/* Swap icon + status badge */}
        <div className="flex flex-col items-center gap-1 shrink-0">
          {cashOnly ? <Banknote className="h-4 w-4 text-primary" /> : <ArrowLeftRight className="h-4 w-4 text-primary" />}
          <span className={`text-xs font-medium px-2 py-1 rounded-full border ${status.className}`}>
            {status.label}
          </span>
        </div>

        {/* Other item */}
        <button
          type="button"
          onClick={() => openItem(otherItem)}
          disabled={!otherItem?.id}
          className="flex min-h-11 flex-1 items-center gap-2 min-w-0 justify-end rounded-lg -mx-1 px-1 py-0.5 transition-colors hover:bg-foreground/5 active:bg-foreground/10 disabled:opacity-100 disabled:cursor-default text-right"
        >
          <span className="text-xs font-semibold text-foreground truncate text-right">{otherItem ? tradeItemLabel(otherItem) : "Item"}</span>
          {otherImg ? (
            <img src={cdnThumb(otherImg)} alt="" className="h-10 w-10 rounded-lg object-cover border border-foreground/10 shrink-0" />
          ) : (
            <div className="h-10 w-10 rounded-lg bg-muted border border-foreground/10 shrink-0" />
          )}
        </button>
      </div>

      {cashAmountCents > 0 && !cashOnly && (
        <div className="mx-4 mb-3 flex items-center justify-center gap-2 rounded-full border border-primary/20 bg-primary/[0.08] px-3 py-2 text-xs font-semibold text-foreground/80">
          <Banknote className="h-3.5 w-3.5 text-primary" />
          <span>{cashPayerLabel}: {formatValue(cashAmountCents)}</span>
        </div>
      )}
    </div>
    <ItemPreviewDialog itemId={previewId} open={!!previewId} onOpenChange={(o) => !o && setPreviewId(null)} />
    </>
  );
};

export default TradeContextCard;
