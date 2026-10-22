import { readFileSync } from "node:fs";
import { join } from "node:path";
import { describe, expect, it } from "vitest";

const readSource = (path: string) => readFileSync(join(process.cwd(), path), "utf8");

describe("mobile visual layout", () => {
  it("keeps proposal filters readable in a horizontal scroller", () => {
    const source = readSource("src/pages/Matches.tsx");

    expect(source).toContain('activeTab === "all" ? matches');
    expect(source).toContain('onClick={() => setActiveTab("all")}');
    expect(source).toContain("Todos ({counts?.all ?? matches.length})");
    expect(source).toContain("overflow-x-auto");
    expect(source).toContain("h-11 shrink-0");
    expect(source).not.toContain("grid grid-cols-4");
  });

  it("keeps the empty profile card compact above the bottom navigation", () => {
    const source = readSource("src/pages/MeuPerfil.tsx");

    expect(source).toContain('GlassCard className="mb-24 p-5 flex flex-col items-center gap-2.5 text-center"');
  });

  it("fills Explore behind the navbar and hides navigation during overlays", () => {
    const source = readSource("src/pages/Explorar.tsx");

    expect(source).not.toContain(">\n          Explorar\n        </h1>");
    expect(source).toContain("justify-start w-full pt-0 z-10 min-h-0");
    expect(source).not.toContain("justify-start w-full pb-28 pt-0 z-10");
    expect(source).toContain('{!filtersOpen && !showSelectItem && <BottomNav');
    expect(source).not.toContain("NotificationBell");
  });

  it("shows complete Explore images over adaptive full-card media fill", () => {
    const source = readSource("src/components/SwipeCard.tsx");
    const css = readSource("src/index.css");

    expect(source).toContain("swipe-media-stage");
    expect(source).toContain('className="swipe-media-ambient"');
    expect(source).toContain('className="swipe-media-foreground"');
    expect(source).toContain("getMediaAspectClass");
    expect(source).toContain('objectPosition: imagePosition');
    expect(source).toContain("getMediaScale(currentImageRecord)");
    expect(source).toContain("onLoad={handleImageLoad}");
    expect(css).toContain(".swipe-media-stage--wide .swipe-media-foreground");
    expect(css).toContain("object-position: center center;");
    expect(css).toContain("transform: scale(1);");
    expect(css).toContain(".swipe-media-stage--wide .swipe-media-ambient");
    expect(css).toContain("filter: blur(24px) saturate(85%) contrast(70%) brightness(80%);");
    expect(css).toContain("object-fit: contain;");
    expect(source).not.toContain('className="w-full h-full object-cover object-center"');
  });

  it("keeps media dots below the Dynamic Island while videos stay full-bleed", () => {
    const source = readSource("src/components/SwipeCard.tsx");

    expect(source).toContain('style={{ top: "calc(var(--safe-area-top) + 0.3rem)" }}');
    expect(source).not.toContain("absolute top-0.5 left-1/2");
    expect(source).toContain("w-full h-full object-cover object-center transition-opacity");
  });

  it("places Explore price below a two-line title and keeps metadata wrapping", () => {
    const source = readSource("src/components/SwipeCard.tsx");

    expect(source).toContain("swipe-compact-heading-row flex min-w-0 flex-col");
    expect(source).toContain("swipe-compact-title min-w-0 line-clamp-2 break-words");
    expect(source).toContain("swipe-compact-price break-words");
    expect(source).toContain("flex flex-wrap items-center");
  });

  it("adapts Swipe Card readability when media is bright", () => {
    const source = readSource("src/components/SwipeCard.tsx");
    const css = readSource("src/index.css");

    expect(source).toContain('import { measureImageTone, type MediaTone } from "@/lib/mediaContrast";');
    expect(source).toContain('const [mediaTone, setMediaTone] = useState<MediaTone>("neutral");');
    expect(source).toContain("data-media-tone={mediaTone}");
    expect(source).toContain("setMediaTone(measureImageTone(event.currentTarget));");
    expect(source).toContain("swipe-card-shell");
    expect(source).toContain("swipe-compact-title");
    expect(source).toContain("swipe-compact-price");
    expect(source).toContain("swipe-compact-chip");
    expect(source).toContain("swipe-detail-glass-panel");
    expect(css).toContain('.swipe-card-shell[data-media-tone="bright"]');
    expect(css).toContain("--swipe-readable-text: rgba(255, 255, 255, 0.98);");
    expect(css).toContain("--swipe-readable-shadow: 0 2px 12px rgba(0, 0, 0, 0.72);");
    expect(css).toContain("--swipe-chip-bg: rgba(0, 0, 0, 0.34);");
    expect(css).toContain("--swipe-detail-surface: rgba(0, 0, 0, 0.64);");
    expect(css).toContain("--swipe-readable-shadow: 0 3px 18px rgba(0, 0, 0, 0.9);");
    expect(css).toContain("--swipe-detail-surface: rgba(3, 6, 10, 0.82);");
  });

  it("uses adaptive detail text classes instead of raw white opacity in item details", () => {
    const cardDetail = readSource("src/components/SwipeCard/CardDetailContent.tsx");
    const panel = readSource("src/components/ItemDetailPanel.tsx");
    const css = readSource("src/index.css");

    expect(cardDetail).toContain("swipe-detail-price");
    expect(cardDetail).toContain("swipe-detail-label");
    expect(cardDetail).toContain("swipe-detail-body");
    expect(cardDetail).toContain("swipe-detail-pill");
    expect(panel).toContain("swipe-detail-surface-card");
    expect(css).toContain(".swipe-detail-price");
    expect(css).toContain(".swipe-detail-body");
    expect(css).toContain(".swipe-detail-surface-card");
  });

  it("keeps expanded Explore details compact and above its floating controls", () => {
    const card = readSource("src/components/SwipeCard.tsx");

    expect(card).toContain("zIndex: standby ? 9 : expanded ? 80 : 60");
    expect(card).toContain("bottom-[calc(var(--safe-area-bottom)+4.5rem)]");
    expect(card).toContain("max-h-[58dvh]");
    expect(card).toContain("min-h-0 flex-1 overflow-y-auto");
  });

  it("reveals the standby card during Explore gestures", () => {
    const source = readSource("src/components/SwipeCard.tsx");

    expect(source).not.toContain("const EXIT_Y");
    expect(source).toContain("dragMomentum={false}");
    expect(source).toContain("const rotate = useTransform(x");
    expect(source).toContain("const standbyOpacity = useTransform(revealProgress, [0, 1], [0, 1]);");
    expect(source).toContain("const standbyScale = useTransform(revealProgress, [0, 1], [0.99, 1]);");
    expect(source).toContain("standby ? { opacity: standbyOpacity } : {}");
  });

  it("reveals the next Explore card only while the active card is moving", () => {
    const source = readSource("src/pages/Explorar.tsx");

    expect(source).toContain("const dragDirectionValue = useMotionValue(0);");
    expect(source).toContain("dragDirectionValue.set(rawX);");
    expect(source).toContain("revealMotionX={dragDirectionValue}");
  });

  it("promotes the prepared Explore card without remounting it", () => {
    const source = readSource("src/pages/Explorar.tsx");

    expect(source).toContain("key={nextItem.id}");
    expect(source).toContain("key={currentItem.id}");
    expect(source).not.toContain("standby-${nextItem.id}");
    expect(source).not.toContain("active-${currentItem.id}-${epoch}");
    expect(source).not.toContain("const [epoch, setEpoch]");
  });

  it("keeps Explore media loading focused on the card the user will see", () => {
    const explore = readSource("src/pages/Explorar.tsx");
    const card = readSource("src/components/SwipeCard.tsx");
    const persistence = explore.slice(explore.indexOf("const recordSwipeInBackground"), explore.indexOf("const handleSwipeComplete"));

    expect(explore).not.toContain("afterNextVideo");
    expect(explore).toContain("visibleItems[1]?.item_images?.slice(0, 10)");
    expect(explore).toContain("visibleItems[2]?.item_images?.[0]");
    expect(explore).toContain('preloadImage(source, "anonymous", "low")');
    expect(explore).toContain("...galleryImages.map(cdnThumb)");
    expect(persistence).not.toContain("queryClient.setQueryData<any[]>");
    expect(persistence).not.toContain("refetchQueries");
    expect(card).toContain('fetchPriority={standby ? "auto" : "high"}');
    expect(card).toContain('willChange: "transform, opacity"');
  });

  it("hides the bottom navigation while configuring the search", () => {
    const source = readSource("src/pages/Explorar.tsx");

    expect(source).toContain('{!filtersOpen && !showSelectItem && <BottomNav activeTab="explorar" />}');
    expect(source).toContain("<SheetTitle>Configurar busca</SheetTitle>");
  });

  it("shares Explore items through the native share helper with a public URL", () => {
    const source = readSource("src/pages/Explorar.tsx");
    const packageSource = readSource("package.json");

    expect(source).toContain("shareContent({");
    expect(source).toContain("buildPublicItemUrl(currentItem.id)");
    expect(packageSource).toContain('"@capacitor/share"');
  });

  it("anchors the opaque card's reading gradient to content and fades the fitted photo edges", () => {
    const card = readSource("src/components/SwipeCard.tsx");
    const source = readSource("src/index.css");

    expect(card).toContain("swipe-compact-info");
    expect(card).not.toContain("swipe-edge-glass-bottom-compact");
    expect(source).toContain("background-color: #101213;");
    expect(source).not.toContain(".swipe-compact-info::before");
    expect(source).toContain("--swipe-foreground-top-fade");
    expect(source).toContain("black min(32px, 8%)");
    expect(source).toContain("black max(calc(100% - 32px), 92%)");
    expect(source).toContain("filter: blur(24px) saturate(85%) contrast(70%) brightness(80%);");
    expect(source).not.toContain("grayscale(1)");
    expect(source).not.toContain("#080a0b 100%");
    expect(source).not.toContain("#080a0b 95%");
    expect(card).toContain("bottom: expanded ? 0 : compactInfoHeight + 8");
    expect(card).not.toContain('height: portrait ? "82%" : "100%"');
    expect(card).toContain("maskSize: imageMaskSize");
    expect(source).toContain("mask-image: var(--swipe-foreground-top-fade);");
    expect(source).toContain("-webkit-mask-image: var(--swipe-foreground-top-fade);");
    expect(source).not.toContain("mask-composite: intersect;");
    expect(source).toContain("height: min(26%, 238px);");
    expect(source).not.toContain("backdrop-filter: blur(10px) saturate(110%);");
    expect(source).toContain("rgba(0, 0, 0, 0.22), transparent");
  });

  it("uses lighter Explore actions and a tuned floating glass navbar", () => {
    const actions = readSource("src/components/SwipeCard/SwipeActionButtons.tsx");
    const nav = readSource("src/components/BottomNav.tsx");
    const css = readSource("src/index.css");

    expect(actions).toContain('className="flex items-center justify-center gap-7 pointer-events-none"');
    expect(actions).toContain("swipe-action-button pointer-events-auto");
    expect(css).toContain(".swipe-action-button {");
    expect(actions).toContain("h-14 w-14");
    expect(actions).toContain("h-6 w-6");
    expect(css).toContain("border: 1px solid rgba(255, 255, 255, 0.15)");
    expect(css).not.toContain("inset 0 1px 1px rgba(255, 255, 255, 0.18)");
    expect(actions).toContain('disabled ? "opacity-50" : ""');
    expect(actions).not.toContain("disabled:opacity-50");
    expect(actions).toContain("opacity: likeHighlight");
    expect(actions).not.toContain("boxShadow:");
    expect(nav).toContain("hypou-bottom-nav");
    expect(css).toContain(".hypou-bottom-nav");
    expect(css).toContain("backdrop-filter: blur(16px);");
  });

  it("keeps the proposal drawer above the native keyboard", () => {
    const dialog = readSource("src/components/SelectItemDialog.tsx");
    const css = readSource("src/index.css");
    const html = readSource("index.html");
    const capacitorConfig = readSource("capacitor.config.ts");
    const iosSync = readSource("scripts/sync-ios-web.mjs");
    const main = readSource("src/main.tsx");
    const messageInput = readSource("src/pages/Conversa/MessageInput.tsx");

    expect(dialog).toContain("proposal-drawer");
    expect(dialog).toContain("shouldScaleBackground={false}");
    expect(dialog).toContain("overflow-y-auto");
    expect(dialog).toContain("cashInputRef");
    expect(dialog).not.toContain("scrollIntoView");
    expect(dialog).not.toContain("window.setTimeout");
    expect(dialog).toContain("text-[16px]");
    expect(dialog).toContain("proposal-item-list");
    expect(dialog).toContain("proposal-range-warning");
    expect(dialog).toContain("proposal-cash-note");
    expect(html).toContain("maximum-scale=1");
    expect(html).toContain("user-scalable=no");
    expect(capacitorConfig).toContain("resize: KeyboardResize.Native");
    expect(iosSync).toContain('resize: "native"');
    expect(main).toContain("KeyboardResize.Native");
    expect(main).toContain('Keyboard.addListener("keyboardDidShow", showKeyboard)');
    expect(css).toContain("body.keyboard-visible .proposal-drawer");
    expect(css).toContain("body.keyboard-visible .proposal-item-list");
    expect(css).toContain("max-height: calc(100dvh - var(--safe-area-top));");
    expect(css).toContain("-webkit-text-size-adjust: 100%;");
    expect(css).toContain("input,");
    expect(css).toContain("font-size: 16px;");
    expect(css).toContain("scroll-margin-block: 1rem;");
    expect(messageInput).not.toContain("--keyboard-height");
    expect(css).not.toContain("--keyboard-height");
  });

  it("keeps item forms keyboard-safe and exposes photo source choices", () => {
    const novo = readSource("src/pages/NovoItem.tsx");
    const editar = readSource("src/pages/EditarItem.tsx");
    const perfil = readSource("src/pages/Perfil.tsx");
    const css = readSource("src/index.css");

    for (const source of [novo, editar]) {
      expect(source).toContain("<SheetTitle className=\"text-foreground text-center\">Adicionar foto</SheetTitle>");
      expect(source).toContain("Tirar foto");
      expect(source).toContain("Escolher da galeria");
      expect(source).toContain("item-form-scroll");
      expect(source).toContain("item-form-submit");
      expect(source).toContain("keyboard-dismiss-on-input");
      expect(source).toContain("<MediaViewerDialog media={mediaViewer}");
      expect(source).not.toContain("isNativePlatform() ? handleItemPhotos()");
      expect(source).not.toContain("isNativePlatform() ? handleNewPhotos()");
    }

    expect(css).toContain("body.keyboard-visible .item-form-scroll");
    expect(css).toContain("scroll-padding-bottom: calc(9rem + var(--safe-area-bottom));");
    expect(css).toContain("body.keyboard-visible .keyboard-dismiss-on-input");
    expect(css).toContain("padding-bottom: calc(1rem + var(--safe-area-bottom));");
    expect(perfil).toContain("keyboard-dismiss-on-input");
    expect(novo).toContain('Capacitor.getPlatform() === "android"');
    expect(novo).toContain('isAndroid ? "pb-2" : "pb-[calc(0.5rem+var(--safe-area-bottom))]"');
  });

  it("keeps form dialogs scrollable inside the resized viewport", () => {
    const dialog = readSource("src/components/ui/dialog.tsx");
    const alertDialog = readSource("src/components/ui/alert-dialog.tsx");
    const sheet = readSource("src/components/ui/sheet.tsx");
    const ratingDialog = readSource("src/components/RatingDialog.tsx");
    const confirmation = readSource("src/pages/ConfirmarCodigo.tsx");
    const recovery = readSource("src/pages/RecuperarSenha.tsx");
    const reset = readSource("src/pages/ResetPassword.tsx");

    for (const source of [dialog, alertDialog]) {
      expect(source).toContain("max-h-[calc(100dvh-2rem)]");
      expect(source).toContain("overflow-y-auto overscroll-contain");
    }

    expect(ratingDialog).toContain("flex overflow-y-auto");
    expect(ratingDialog).toContain("my-auto w-full max-w-sm");
    expect(sheet).toContain("max-h-[calc(100dvh-var(--safe-area-top))] overflow-y-auto overscroll-contain");

    for (const source of [confirmation, recovery, reset]) {
      expect(source).toContain("min-h-[100dvh]");
      expect(source).toContain("overflow-y-auto");
    }
  });

  it("supports Instagram-like pinch zoom in the full-screen media viewer", () => {
    const mediaViewer = readSource("src/components/MediaViewerDialog.tsx");

    expect(mediaViewer).toContain("MAX_ZOOM = 4");
    expect(mediaViewer).toContain("onTouchMove={type === \"image\" ? handleImageTouchMove : undefined}");
    expect(mediaViewer).toContain("touch-none");
    expect(mediaViewer).toContain("translate3d(${zoom.x}px, ${zoom.y}px, 0) scale(${zoom.scale})");
  });

  it("shows video attachment as a first-class chat action", () => {
    const input = readSource("src/pages/Conversa/MessageInput.tsx");

    expect(input).toContain("Anexar mídia");
    expect(input).toContain("handleVideoPick");
    expect(input).toContain('onFileSelect(file, "video")');
    expect(input).toContain("<span className=\"text-xs text-foreground/70 font-semibold\">Vídeo</span>");
  });

  it("keeps bottom navigation below overlays and proposal drawers", () => {
    const nav = readSource("src/components/BottomNav.tsx");
    const explore = readSource("src/pages/Explorar.tsx");
    const routes = readSource("src/routes/ProductRoutes.tsx");
    const css = readSource("src/index.css");

    expect(nav).toContain("zIndex: 40");
    expect(nav).toContain("shouldHideBottomNav");
    expect(nav).toContain("hypou-bottom-nav-wrapper");
    expect(css).toContain('body[data-bottom-nav-hidden="true"] .hypou-bottom-nav-wrapper');
    expect(explore).toContain("{!filtersOpen && !showSelectItem && <BottomNav");
    expect(routes).toContain('<Route path="/item/:itemId" element={<ItemRedirect />} />');
  });

  it("blocks pull refresh in overlays and item forms", () => {
    for (const overlay of ["dialog", "drawer", "sheet"]) {
      expect(readSource(`src/components/ui/${overlay}.tsx`)).toContain('data-pull-refresh-disabled="true"');
    }

    expect(readSource("src/pages/NovoItem.tsx")).toContain("<ScreenLayout refreshable={false}>");
    expect(readSource("src/pages/EditarItem.tsx")).toContain("<ScreenLayout refreshable={false}>");
    expect(readSource("src/pages/Perfil.tsx")).not.toContain("ScreenLayout");
    expect(readSource("src/pages/Chamada.tsx")).not.toContain("ScreenLayout");
  });

  it("keeps the onboarding progress below the iPhone Dynamic Island", () => {
    const source = readSource("src/pages/Perfil.tsx");

    expect(source).toContain("pt-[calc(var(--safe-area-top)+0.75rem)]");
  });

  it("uses only the global pull-to-refresh controller in Chat", () => {
    const source = readSource("src/pages/Chat.tsx");

    expect(source).not.toContain('import PullToRefresh from "@/components/PullToRefresh"');
    expect(source).toContain("<ScreenLayout onRefresh={handleRefresh}>");
    expect(source).toContain('className="relative flex-1 w-full z-10 pb-28 overflow-y-auto no-scrollbar"');
  });

  it("keeps archive actions in chat selection and open conversation menu", () => {
    const chat = readSource("src/pages/Chat.tsx");
    const conversa = readSource("src/pages/Conversa.tsx");
    const header = readSource("src/pages/Conversa/ChatHeader.tsx");

    expect(chat).toContain("Pressione e segure para selecionar.");
    expect(chat).toContain("Arquivar (");
    expect(chat).toContain("Desarquivar conversa");
    expect(conversa).toContain("useArchiveConversation");
    expect(conversa).toContain("handleArchiveConversation");
    expect(header).toContain("onArchiveConversation");
    expect(header).toContain("Arquivar conversa");
  });

  it("keeps Explore progression stable across pull refreshes", () => {
    const source = readSource("src/pages/Explorar.tsx");

    expect(source).toContain("const [dismissedItemIds, setDismissedItemIds] = useState<Set<string>>");
    expect(source).toContain("const visibleItems = useMemo(");
    expect(source).toContain("const advanceCard = useCallback((itemId: string) => {");
    expect(source).not.toContain("findRefreshIndex");
    expect(source).toContain("<ScreenLayout edgeToEdgeTop onRefresh={handleRefresh}>");
    expect(source).toContain('queryClient.invalidateQueries({ queryKey: ["explore-items", user?.id] })');
  });

  it("keeps in-app toasts below the iPhone Dynamic Island", () => {
    const css = readSource("src/index.css");
    const radixToast = readSource("src/components/ui/toast.tsx");
    const sonnerToast = readSource("src/components/ui/sonner.tsx");

    expect(css).toContain("--toast-safe-top:");
    expect(css).toContain("max(calc(var(--safe-area-top) + 0.75rem), 4.75rem)");
    expect(radixToast).toContain("top-[var(--toast-safe-top)]");
    expect(radixToast).not.toContain("fixed top-0 z-[100]");
    expect(sonnerToast).toContain('position="top-center"');
    expect(sonnerToast).toContain('mobileOffset={{ top: "var(--toast-safe-top)" }}');
    expect(sonnerToast).toContain('offset={{ top: "var(--toast-safe-top)" }}');
  });
});
