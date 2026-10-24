import { ArrowLeft, MagnifyingGlass as Search, SlidersHorizontal, X, ArrowsDownUp as ArrowUpDown, CircleNotch as Loader2 } from "@phosphor-icons/react";
import { useState, useCallback, useMemo, useRef, useEffect } from "react";
import { Link, useNavigate } from "react-router-dom";
import { useAuth } from "@/hooks/useAuth";
import { useQuery } from "@tanstack/react-query";
import { searchItems, type SearchFilters } from "@/services/searchService";
import { formatValue } from "@/lib/utils";
import ScreenLayout from "@/components/ScreenLayout";
import BottomNav from "@/components/BottomNav";
import { Skeleton } from "@/components/ui/skeleton";
import { AnimatePresence, motion } from "framer-motion";
import { categories, conditions } from "@/constants/categories";
import { useRealtimeInvalidate } from "@/hooks/useRealtimeInvalidate";

const SORT_OPTIONS = [
  { value: "recent" as const, label: "Mais recentes" },
  { value: "price_asc" as const, label: "Menor preço" },
  { value: "price_desc" as const, label: "Maior preço" },
];

const EMPTY_RESULTS: any[] = [];

const Busca = () => {
  const navigate = useNavigate();
  const { user } = useAuth();
  const [query, setQuery] = useState("");
  const [showFilters, setShowFilters] = useState(false);
  const [category, setCategory] = useState<string | null>(null);
  const [condition, setCondition] = useState<string | null>(null);
  const [sort, setSort] = useState<"recent" | "price_asc" | "price_desc">("recent");
  const [debouncedQuery, setDebouncedQuery] = useState("");
  const debounceRef = useRef<ReturnType<typeof setTimeout> | null>(null);

  const handleQueryChange = useCallback((val: string) => {
    setQuery(val);
    if (debounceRef.current) clearTimeout(debounceRef.current);
    debounceRef.current = setTimeout(() => setDebouncedQuery(val), 400);
  }, []);

  useEffect(() => () => {
    if (debounceRef.current) clearTimeout(debounceRef.current);
  }, []);

  const [page, setPage] = useState(0);
  const [allResults, setAllResults] = useState<any[]>([]);
  const [hasMore, setHasMore] = useState(true);
  const [loadingMore, setLoadingMore] = useState(false);
  const [loadMoreFailed, setLoadMoreFailed] = useState(false);
  const PAGE_SIZE = 20;

  const filters: SearchFilters = useMemo(() => ({
    query: debouncedQuery,
    category: category || undefined,
    condition: condition || undefined,
    sort,
    page: 0,
    pageSize: PAGE_SIZE,
  }), [debouncedQuery, category, condition, sort]);
  const filterKey = JSON.stringify(filters);
  const currentFilterKey = useRef(filterKey);
  currentFilterKey.current = filterKey;

  const hasFilters = !!debouncedQuery || !!category || !!condition;

  // Live: novos itens / mudanças aparecem sem reload
  useRealtimeInvalidate(
    [{ table: "items", invalidateKeys: [["search-items"]] }],
    !!user && hasFilters
  );

  const { data: results = EMPTY_RESULTS, isLoading, isError, isFetching, refetch } = useQuery({
    queryKey: ["search-items", user?.id, filters],
    queryFn: () => searchItems(user!.id, filters),
    enabled: !!user && hasFilters,
    staleTime: 30_000,
  });

  // Reset pagination when filters change
  useEffect(() => {
    setPage(0);
    setAllResults([]);
    setHasMore(true);
    setLoadingMore(false);
    setLoadMoreFailed(false);
  }, [debouncedQuery, category, condition, sort]);

  // Merge first page results
  useEffect(() => {
    if (results.length > 0 && page === 0) {
      setAllResults(results);
      setHasMore(results.length >= PAGE_SIZE);
    } else if (results.length === 0 && page === 0) {
      setAllResults([]);
      setHasMore(false);
    }
  }, [results, page]);

  const loadMore = useCallback(async () => {
    if (!user || !hasFilters || loadingMore || !hasMore) return;
    setLoadingMore(true);
    setLoadMoreFailed(false);
    const nextPage = page + 1;
    const requestedFilterKey = filterKey;
    try {
      const moreResults = await searchItems(user.id, { ...filters, page: nextPage, pageSize: PAGE_SIZE });
      if (currentFilterKey.current !== requestedFilterKey) return;
      setAllResults((prev) => [...prev, ...moreResults]);
      setPage(nextPage);
      setHasMore(moreResults.length >= PAGE_SIZE);
    } catch {
      if (currentFilterKey.current === requestedFilterKey) setLoadMoreFailed(true);
    } finally {
      if (currentFilterKey.current === requestedFilterKey) setLoadingMore(false);
    }
  }, [user, hasFilters, loadingMore, hasMore, page, filters, filterKey]);

  // Infinite scroll observer
  const sentinelRef = useRef<HTMLDivElement>(null);
  useEffect(() => {
    const el = sentinelRef.current;
    if (!el || !hasMore || !hasFilters || loadMoreFailed) return;
    const observer = new IntersectionObserver(
      ([entry]) => { if (entry.isIntersecting) loadMore(); },
      { threshold: 0.1 }
    );
    observer.observe(el);
    return () => observer.disconnect();
  }, [hasMore, hasFilters, loadMore, loadMoreFailed]);

  const clearFilters = () => {
    setQuery("");
    setDebouncedQuery("");
    setCategory(null);
    setCondition(null);
    setSort("recent");
  };

  const activeFilterCount = [category, condition].filter(Boolean).length;

  return (
    <ScreenLayout>
      <header className="relative z-40 flex w-full items-center gap-3 px-5 pt-6 pb-2 shrink-0">
        <button
          aria-label="Voltar"
          onClick={() => navigate(-1)}
          className="h-11 w-11 rounded-full flex items-center justify-center bg-card border border-foreground/10 text-foreground/60 hover:text-foreground transition-all shrink-0"
        >
          <ArrowLeft className="h-5 w-5" />
        </button>
        <div className="flex-1 relative">
          <Search className="absolute left-4 top-1/2 -translate-y-1/2 h-4 w-4 text-foreground/30" />
          <input
            type="text"
            value={query}
            onChange={(e) => handleQueryChange(e.target.value)}
            aria-label="Buscar itens"
            placeholder="Buscar itens..."
            autoFocus
            className="w-full bg-card border border-foreground/10 text-foreground rounded-full pl-11 pr-10 py-3 text-sm focus:border-primary focus:ring-1 focus:ring-primary focus:outline-none transition-all placeholder:text-foreground/30"
          />
          {query && (
            <button
              aria-label="Limpar busca"
              onClick={() => handleQueryChange("")}
              className="absolute right-0 top-1/2 -translate-y-1/2 h-11 w-11 rounded-full bg-foreground/10 flex items-center justify-center"
            >
              <X className="h-3 w-3 text-foreground/50" />
            </button>
          )}
        </div>
        <button
          aria-label="Filtros da busca"
          aria-expanded={showFilters}
          onClick={() => setShowFilters((v) => !v)}
          className={`h-11 w-11 rounded-full flex items-center justify-center transition-all shrink-0 relative ${
            showFilters || activeFilterCount > 0
              ? "bg-primary text-primary-foreground"
              : "bg-card border border-foreground/10 text-foreground/50"
          }`}
        >
          <SlidersHorizontal className="h-4 w-4" />
          {activeFilterCount > 0 && (
            <span className="absolute -top-1 -right-1 h-4 w-4 rounded-full bg-destructive text-destructive-foreground text-[9px] font-bold flex items-center justify-center">
              {activeFilterCount}
            </span>
          )}
        </button>
      </header>

      {/* Filters */}
      <AnimatePresence>
        {showFilters && (
          <motion.div
            initial={{ height: 0, opacity: 0 }}
            animate={{ height: "auto", opacity: 1 }}
            exit={{ height: 0, opacity: 0 }}
            transition={{ duration: 0.2 }}
            className="overflow-hidden px-5 shrink-0"
          >
            <div className="py-3 space-y-3 max-h-[45dvh] overflow-y-auto">
              <div>
                <p className="text-[10px] font-bold text-muted-foreground uppercase tracking-widest mb-2">Categoria</p>
                <div className="flex flex-wrap gap-1.5">
                  {categories.map((cat) => (
                    <button
                      key={cat.label}
                      aria-pressed={category === cat.label}
                      onClick={() => setCategory(category === cat.label ? null : cat.label)}
                      className={`min-h-11 px-3 py-1.5 rounded-full text-xs font-medium transition-all ${
                        category === cat.label
                          ? "bg-primary text-primary-foreground"
                          : "bg-card border border-foreground/10 text-foreground/50"
                      }`}
                    >
                      {cat.emoji} {cat.label}
                    </button>
                  ))}
                </div>
              </div>
              <div>
                <p className="text-[10px] font-bold text-muted-foreground uppercase tracking-widest mb-2">Condição</p>
                <div className="flex flex-wrap gap-1.5">
                  {conditions.map((c) => (
                    <button
                      key={c.value}
                      aria-pressed={condition === c.value}
                      onClick={() => setCondition(condition === c.value ? null : c.value)}
                      className={`min-h-11 px-3 py-1.5 rounded-full text-xs font-medium transition-all ${
                        condition === c.value
                          ? "bg-primary text-primary-foreground"
                          : "bg-card border border-foreground/10 text-foreground/50"
                      }`}
                    >
                      {c.label}
                    </button>
                  ))}
                </div>
              </div>
              <div>
                <p className="text-[10px] font-bold text-muted-foreground uppercase tracking-widest mb-2">Ordenar por</p>
                <div className="flex flex-wrap gap-1.5">
                  {SORT_OPTIONS.map((opt) => (
                    <button
                      key={opt.value}
                      aria-pressed={sort === opt.value}
                      onClick={() => setSort(opt.value)}
                      className={`min-h-11 px-3 py-1.5 rounded-full text-xs font-medium transition-all flex items-center gap-1 ${
                        sort === opt.value
                          ? "bg-primary text-primary-foreground"
                          : "bg-card border border-foreground/10 text-foreground/50"
                      }`}
                    >
                      <ArrowUpDown className="h-3 w-3" />
                      {opt.label}
                    </button>
                  ))}
                </div>
              </div>
              {(category || condition) && (
                <button
                  onClick={clearFilters}
                  className="min-h-11 px-2 text-primary text-xs font-bold uppercase tracking-wider"
                >
                  Limpar filtros
                </button>
              )}
            </div>
          </motion.div>
        )}
      </AnimatePresence>

      {/* Results */}
      <main className="flex-1 w-full px-5 overflow-y-auto no-scrollbar pb-28">
        {!hasFilters ? (
          <div className="flex flex-col items-center justify-center py-16 text-center">
            <motion.div
              initial={{ scale: 0 }}
              animate={{ scale: 1 }}
              transition={{ type: "spring", stiffness: 300, damping: 20 }}
              className="h-16 w-16 rounded-2xl bg-primary/8 border border-primary/10 flex items-center justify-center mb-5"
            >
              <Search className="h-7 w-7 text-primary/60" />
            </motion.div>
            <h2 className="text-xl font-bold text-foreground">Busque por algo que você quer trocar</h2>
            <p className="mt-2 text-muted-foreground text-sm leading-relaxed max-w-[280px]">
              Digite um item, cidade ou categoria para encontrar oportunidades melhores.
            </p>
          </div>
        ) : isLoading ? (
          <div className="grid grid-cols-2 gap-3 mt-3">
            {[...Array(6)].map((_, i) => (
              <Skeleton key={i} className="h-52 rounded-2xl" />
            ))}
          </div>
        ) : isError ? (
          <div role="alert" className="flex flex-col items-center py-16 text-center">
            <h2 className="text-lg font-bold text-foreground">Não foi possível carregar a busca</h2>
            <p className="mt-2 text-sm text-muted-foreground">Confira sua conexão e tente novamente.</p>
            <button onClick={() => void refetch()} disabled={isFetching} className="mt-4 min-h-11 px-4 text-primary text-sm font-bold disabled:opacity-50">
              Tentar novamente
            </button>
          </div>
        ) : allResults.length === 0 ? (
          <div className="flex flex-col items-center justify-center py-20 text-center">
            <motion.div
              initial={{ scale: 0 }}
              animate={{ scale: 1 }}
              transition={{ type: "spring", stiffness: 300, damping: 20 }}
              className="h-20 w-20 rounded-2xl bg-foreground/5 flex items-center justify-center mb-4"
            >
              <span className="text-4xl">😕</span>
            </motion.div>
            <h2 className="text-lg font-bold text-foreground mb-1">Nenhum resultado</h2>
            <p className="text-muted-foreground text-sm max-w-xs">
              Tente buscar com outros termos ou remova os filtros.
            </p>
            <button onClick={clearFilters} className="mt-4 min-h-11 px-2 text-primary text-xs font-bold uppercase tracking-wider">
              Limpar busca
            </button>
          </div>
        ) : (
          <>
            <p className="text-xs text-muted-foreground mt-3 mb-2">{allResults.length}{hasMore ? "+" : ""} resultado{allResults.length !== 1 ? "s" : ""}</p>
            <div className="grid grid-cols-2 gap-3">
              {allResults.map((item: any) => {
                const mainImage = item.item_images?.sort((a: any, b: any) => a.position - b.position)[0];
                return (
                  <motion.div
                    key={item.id}
                    initial={{ opacity: 0, y: 10 }}
                    animate={{ opacity: 1, y: 0 }}
                  >
                    <Link to={`/explorar?item=${item.id}`} className="block rounded-2xl bg-card border border-foreground/5 overflow-hidden hover:border-primary/30 transition-all">
                    <div className="aspect-square relative">
                      {mainImage ? (
                        <img
                          src={mainImage.image_url}
                          alt={item.name}
                          className="w-full h-full object-cover"
                          loading="lazy"
                        />
                      ) : (
                        <div className="w-full h-full bg-muted flex items-center justify-center text-foreground/10 text-xs">
                          Sem foto
                        </div>
                      )}
                      <div className="absolute bottom-0 inset-x-0 bg-gradient-to-t from-scrim/60 to-transparent p-2">
                        <span className="text-on-media text-xs font-bold">
                          {formatValue(item.market_value)}
                        </span>
                      </div>
                    </div>
                    <div className="p-3">
                      <p className="text-[10px] font-bold text-primary uppercase tracking-wider mb-0.5">
                        {item.category}
                      </p>
                      <h3 className="text-sm font-bold text-foreground leading-tight truncate">
                        {item.name}
                      </h3>
                      {item.profiles?.display_name && (
                        <p className="text-[10px] text-muted-foreground mt-1 truncate">
                          por {item.profiles.display_name}
                        </p>
                      )}
                    </div>
                    </Link>
                  </motion.div>
                );
              })}
            </div>

            {/* Infinite scroll sentinel */}
            {loadMoreFailed ? (
              <div role="alert" className="py-6 text-center">
                <p className="text-sm text-muted-foreground">Não foi possível carregar mais itens.</p>
                <button onClick={() => void loadMore()} className="mt-2 min-h-11 px-4 text-primary text-sm font-bold">Tentar novamente</button>
              </div>
            ) : hasMore && (
              <div ref={sentinelRef} className="flex justify-center py-6">
                {loadingMore && <Loader2 className="h-5 w-5 animate-spin text-primary" />}
              </div>
            )}
          </>
        )}
      </main>

      <BottomNav activeTab="explorar" />
    </ScreenLayout>
  );
};

export default Busca;
