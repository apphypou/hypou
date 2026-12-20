import { useState } from "react";
import { useInfiniteQuery } from "@tanstack/react-query";
import { CaretRight, Sparkle } from "@phosphor-icons/react";
import { Sheet, SheetContent, SheetDescription, SheetHeader, SheetTitle } from "@/components/ui/sheet";
import { getWishMatches } from "@/services/wishlistService";
import { cdnThumb } from "@/lib/imageUrl";
import { formatValue } from "@/lib/utils";

type Props = { userId: string; onSelect: (id: string) => void };

export default function WishMatches({ userId, onSelect }: Props) {
  const [open, setOpen] = useState(false);
  const query = useInfiniteQuery({
    queryKey: ["wish-matches", userId],
    initialPageParam: 0,
    queryFn: ({ pageParam, signal }) => getWishMatches(pageParam, signal),
    getNextPageParam: (last, _, offset) => {
      const next = offset + last.items.length;
      return last.items.length && next < last.total ? next : undefined;
    },
    refetchOnMount: "always",
    retry: 1,
  });
  const total = query.data?.pages[0]?.total ?? 0;
  if (!total && !open) return null;
  const items = query.data?.pages.flatMap(page => page.items) ?? [];
  const unique = new Map(items.map(item => [item.item_id, item]));
  return (
    <>
      {total > 0 && (
        <button type="button" onClick={() => setOpen(true)} aria-haspopup="dialog"
          style={{ top: "calc(var(--safe-area-top) + 3.25rem)" }}
          className="absolute left-4 z-[70] flex min-h-11 max-w-[calc(100%-5rem)] items-center active:scale-95">
          <span className="flex min-w-0 items-center gap-1.5 rounded-full bg-primary px-3 py-2 text-xs font-bold text-primary-foreground shadow-md">
            <Sparkle weight="fill" aria-hidden className="size-4 shrink-0" />
            <span className="truncate">{total} {total === 1 ? "match realizado" : "matches realizados"}</span>
            <CaretRight weight="bold" aria-hidden className="size-3 shrink-0" />
          </span>
        </button>
      )}
      <Sheet open={open} onOpenChange={setOpen}>
        <SheetContent side="bottom" className="max-h-[78dvh] rounded-t-3xl bg-background pb-[calc(var(--safe-area-bottom)+1.5rem)]">
          <SheetHeader>
            <SheetTitle>Matches realizados</SheetTitle>
            <SheetDescription>Anúncios que combinam com seus desejos. Toque para ver o item e fazer uma proposta.</SheetDescription>
          </SheetHeader>
          <div className="mt-4 divide-y divide-border">
            {[...unique.values()].map(item => (
              <button key={item.item_id} type="button"
                className="flex w-full items-center gap-3 py-3 text-left active:opacity-75"
                onClick={() => { setOpen(false); onSelect(item.item_id); }}>
                {item.image_url && <img src={cdnThumb(item.image_url)} alt="" loading="lazy" className="size-14 shrink-0 rounded-xl object-cover" />}
                <span className="min-w-0 flex-1">
                  <span className="block truncate font-bold">{item.name}</span>
                  <span className="block truncate text-sm text-muted-foreground">{formatValue(item.market_value)}{item.location && " · " + item.location}</span>
                </span>
                <CaretRight aria-hidden className="size-5 shrink-0 text-primary" />
              </button>
            ))}
          </div>
          {!total && <p role="status">Nenhum anúncio disponível agora.</p>}
          {query.hasNextPage && <button className="app-button-secondary mt-3 w-full" disabled={query.isFetching}
            onClick={() => void query.fetchNextPage()}>
            {query.isFetchNextPageError ? "Tentar novamente" : query.isFetchingNextPage ? "Carregando…" : "Ver mais"}
          </button>}
        </SheetContent>
      </Sheet>
    </>
  );
}
