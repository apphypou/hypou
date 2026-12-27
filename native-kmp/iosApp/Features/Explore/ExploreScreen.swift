import SwiftUI
import AVKit
import UIKit
import Combine
import HypouShared

/// Platform view only. The shared controller owns filtering, navigation, paging, identity and retry decisions.
public struct ExploreScreen: View {
    private let controller: ExploreController
    private let demo: Bool
    private let brandFixture: Bool
    private var brandedPresentation: Bool { !demo || brandFixture }
    @Environment(\.scenePhase) private var scenePhase
    @State private var shareSheet: ExploreSystemShare?
    @State private var bookmarks: ExploreSavedState
    @State private var matches: ExploreWishMatchesState
    @State private var showingWishMatches=false
    @State private var showingSaved=false
    @State private var returnToSaved=false
    @State private var savedAnchor:String?
    @State private var loginPrompt=false
    @State private var loginMessage=""
    private let onGuestSeller:((ExploreAd)->Void)?
    private let onGuestOffer: ((ExploreAd)->Void)?
    private let onOffer: ((ExploreAd) -> Void)?
    private let onCreateListing: (() -> Void)?
    private let onGuestAccount: ((Bool) -> Void)?
    @State private var state: ExploreState
    @State private var term = ""
    @State private var filters = false
    @State private var pendingSavedFromFilters=false
    @State private var inlineDetailID:String?
    @State private var visibleAnchor: (String, Int32)?
    @State private var detailY: Int32 = 0
    @AppStorage("hypou.ios.explore.categories-price.v1") private var saved = Data()

    /// Smoke-only entry point. A live host uses init(controller:onOffer:) scoped to its signed-in identity.
    public init() {
        let c = ExploreController(port: ExploreFixturePort(pageSize: 2))
        self.init(controller: c, demo: true, onGuestSeller:nil,onGuestOffer:nil, onOffer: nil)
    }
    #if DEBUG
    /// Dedicated UI tests only. Readable demo data, no persisted filters, token, socket or network adapter.
    public init(fixturePageSize: Int32, brandFixture:Bool = false, filteredEmpty:Bool = false,
                emptyCatalog:Bool = false, onCreateListing:(()->Void)?=nil,onGuestAccount:((Bool)->Void)?=nil) {
        let port=ExploreFixturePort(pageSize:fixturePageSize)
        if emptyCatalog {port.emptyForPreview()}
        let controller = ExploreController(port:port)
        // Synthetic term cannot match any current fixture. Both normal and empty
        // flow exercise the real branded view, without a live transport.
        if brandFixture && filteredEmpty {
            _ = controller.filters(term:"qa-fixture-no-results",categories:[],minimum:"",maximum:"",condition:"",order:"recent")
        }
        self.init(controller: controller, demo: true, brandFixture:brandFixture, onGuestSeller:nil,onGuestOffer:nil, onOffer:nil,
            onCreateListing:onCreateListing,onGuestAccount:onGuestAccount)
    }
    #endif
    public init(controller: ExploreController, onGuestSeller:((ExploreAd)->Void)? = nil,onGuestOffer: ((ExploreAd)->Void)? = nil,
                onOffer: ((ExploreAd) -> Void)? = nil,onCreateListing:(()->Void)?=nil,onGuestAccount:((Bool)->Void)?=nil) {
        self.init(controller: controller, demo: false, onGuestSeller:onGuestSeller,onGuestOffer:onGuestOffer, onOffer: onOffer,
            onCreateListing:onCreateListing,onGuestAccount:onGuestAccount)
    }
    private init(controller: ExploreController, demo: Bool, brandFixture:Bool = false, onGuestSeller:((ExploreAd)->Void)?,onGuestOffer:((ExploreAd)->Void)?, onOffer: ((ExploreAd) -> Void)?,
                 onCreateListing:(()->Void)?=nil,onGuestAccount:((Bool)->Void)?=nil) {
        self.controller = controller; self.demo = demo; self.brandFixture = brandFixture; self.onOffer = onOffer; self.onGuestOffer=onGuestOffer;self.onGuestSeller=onGuestSeller
        self.onCreateListing=onCreateListing;self.onGuestAccount=onGuestAccount
        _state = State(initialValue: controller.state)
        _bookmarks=State(initialValue:controller.savedItems.state)
        _matches=State(initialValue:controller.wishMatches.state)
    }

    public var body: some View {
        Group {
            if !brandedPresentation {
                ZStack {
                    feed.opacity(state.surface == .feed ? 1 : 0)
                        .allowsHitTesting(state.surface == .feed).accessibilityHidden(state.surface != .feed)
                    if state.surface != .feed {
                        detail.opacity(state.surface == .detail ? 1 : 0)
                            .allowsHitTesting(state.surface == .detail).accessibilityHidden(state.surface != .detail)
                    }
                    if state.surface == .seller { seller }
                }
            } else {
                ZStack {
                    brandStage.opacity(state.surface == .seller ? 0 : 1)
                        .allowsHitTesting(state.surface != .seller).accessibilityHidden(state.surface == .seller)
                    if state.surface == .seller { seller }
                }.environment(\.colorScheme,.dark)
            }
        }
        .hypouHidesChrome(brandedPresentation && (state.surface == .seller ||
            (state.surface == .detail && (inlineDetailID == nil || returnToSaved)) ||
            showingSaved || showingWishMatches || filters || shareSheet != nil || loginPrompt))
        .background(Color(uiColor: .systemBackground))
        .onAppear {
            if !demo, controller.state.feedPhase == .idle,
               let prefs=try? JSONDecoder().decode(ExploreSettings.self,from:saved) {
                controller.restorePreferences(categories:prefs.categories,minimum:prefs.minimum,maximum:prefs.maximum,condition:"",order:"recent")
            }
            controller.attach { next in
                state=next
                if next.accessDenied {
                    filters=false;pendingSavedFromFilters=false;loginPrompt=false;inlineDetailID=nil;showingWishMatches=false
                }
                if let open=shareSheet {
                    if next.accessDenied || (open.invite
                        ? !emptyFeedReady(next,unfiltered:true)
                        : ExploreItemSharing.shared.current(controller:controller,id:open.id)?.text != open.text) {
                        shareSheet=nil
                    }
                }
                guard !demo, next.feedPhase != .idle else { return }
                let q=next.criteria
                let p=ExploreSettings(categories:q.categories.sorted(),minimum:ExploreRules.shared.formatCents(cents:q.min),
                                     maximum:q.max < 0 ? "" : ExploreRules.shared.formatCents(cents:q.max))
                if (try? JSONDecoder().decode(ExploreSettings.self,from:saved)) != p, let value=try? JSONEncoder().encode(p) { saved=value }
            }
            controller.savedItems.attach { next in
                bookmarks=next
                if !next.enabled { showingSaved=false;returnToSaved=false;savedAnchor=nil }
            }
            controller.wishMatches.attach { next in
                matches=next
                if !next.enabled {showingWishMatches=false}
            }
            controller.start()
            controller.savedItems.refresh()
            refreshWishMatches()
        }
        .onDisappear { shareSheet=nil;pendingSavedFromFilters=false;showingWishMatches=false
            controller.wishMatches.detach();controller.savedItems.detach(); controller.detach() }
        .task(id: watchKey) {
            guard scenePhase == .active, let id=watchedItem else {return}
            while !Task.isCancelled {
                controller.revalidateVisible(id:id)
                do {try await Task.sleep(nanoseconds:30_000_000_000)} catch { return }
            }
        }
        .onChange(of:scenePhase){ phase in if phase == .active {
            controller.savedItems.refresh();refreshWishMatches()
        } else {controller.cancelFeedOffer()} }
        .onChange(of:matches.enabled){ enabled in if enabled {refreshWishMatches()} }
        .onChange(of:state.surface){ surface in
            if surface == .feed {inlineDetailID=nil}
            else {showingWishMatches=false}
            if surface == .feed && returnToSaved {
                returnToSaved=false
                if bookmarks.enabled && !state.accessDenied {controller.savedItems.openCatalog();showingSaved=true}
            }
        }
        .sheet(isPresented:$showingSaved,onDismiss:{controller.savedItems.closeCatalog()}) { savedList }
        .sheet(isPresented:$showingWishMatches) {
            if #available(iOS 16.0,*) {
                wishMatchesSheet.presentationDetents([.large]).presentationDragIndicator(.visible)
            } else { wishMatchesSheet }
        }
        .alert(loginMessage,isPresented:$loginPrompt){ Button("Entendi"){} }
        .sheet(item:$shareSheet) { share in NativeExploreShareSheet(share:share) }
        .sheet(isPresented:$filters,onDismiss:{
            if pendingSavedFromFilters {
                pendingSavedFromFilters=false
                if bookmarks.enabled && !controller.state.accessDenied && controller.state.surface == .feed {
                    savedAnchor=nil;controller.savedItems.openCatalog();showingSaved=true
                }
            }
        }){
            if !brandedPresentation {KMPExploreFilters(controller:controller,criteria:state.criteria)}
            else {
                if #available(iOS 16.0,*) {
                    productionFilters.presentationDetents([.large]).presentationDragIndicator(.visible)
                } else { productionFilters }
            }
        }
    }

    // Existing J16 private KMP store is the source of truth. No new RPC or owner parameter here.
    private func refreshWishMatches() {
        guard !demo,!showingWishMatches,!controller.state.accessDenied,
              controller.wishMatches.state.enabled,controller.wishMatches.state.phase != .loading else {return}
        controller.wishMatches.open()
    }
    private var wishMatchesEntry:Bool {
        !demo && matches.enabled && controller.wishMatches.state.enabled &&
        !state.accessDenied && state.surface == .feed &&
        state.feedPhase == .ready && bookmarks.message.isEmpty &&
        state.offerPhase != .loading && state.offerPhase != .failed &&
        !filters && !showingSaved && !loginPrompt && shareSheet == nil &&
        !matches.entryTitle.isEmpty && !controller.wishMatches.state.entryTitle.isEmpty
    }
    private var wishMatchesTitle:String { matches.entryTitle }
    private var wishMatchesButton:some View {
        Button {
            guard wishMatchesEntry else{return}
            controller.cancelFeedOffer();showingWishMatches=true
        } label: {
            HStack(spacing:6) {
                Image(systemName:matches.phase == .failed ? "exclamationmark.circle" : "sparkles").accessibilityHidden(true)
                Text(wishMatchesTitle).lineLimit(1)
                Image(systemName:"chevron.right").accessibilityHidden(true)
            }.font(HypouBrand.font(size:12,weight:.bold))
             .foregroundColor(.black)
             .padding(.horizontal,12).padding(.vertical,8)
             .background(Capsule().fill(HypouBrand.primary))
             .frame(minHeight:44)
             .contentShape(Rectangle())
        }.buttonStyle(.plain)
        .accessibilityLabel(wishMatchesTitle)
        .accessibilityIdentifier("explore.wish-matches.open")
    }
    private var wishMatchesSheet:some View {
        NavigationView {
            ScrollView {
                VStack(alignment:.leading,spacing:16) {
                    if matches.enabled && controller.wishMatches.state.enabled && !controller.state.accessDenied {
                        Text("Anúncios que combinam com seus desejos. Toque para ver o item e fazer uma proposta.")
                            .foregroundColor(.secondary)
                        ForEach(matches.items,id:\.itemId){ item in
                            Button {
                                guard showingWishMatches,controller.state.surface == .feed,!controller.state.accessDenied,
                                      controller.wishMatches.state.enabled else {return}
                                // Preview rows alone never authorize detail or an offer.
                                if controller.openWishMatch(id:item.itemId) {
                                    inlineDetailID=nil;showingWishMatches=false
                                }
                            } label: {
                                HStack(spacing:12) {
                                    // No new URL loader in this patch. Private preview thumbnails
                                    // require the existing trusted media transport to be reviewed.
                                    Image(systemName:"photo").font(.title2).foregroundColor(.secondary)
                                        .frame(width:56,height:56)
                                        .background(Color(uiColor:.secondarySystemBackground),in:RoundedRectangle(cornerRadius:12))
                                        .accessibilityHidden(true)
                                    VStack(alignment:.leading,spacing:4) {
                                        Text(item.name).font(.headline).fixedSize(horizontal:false,vertical:true)
                                        Text(ExploreRules.shared.formatCents(cents:item.cents)).font(.subheadline)
                                        if let location=item.location,!location.isEmpty {
                                            Text(location).font(.caption).foregroundColor(.secondary)
                                        }
                                    }
                                    Spacer(minLength:4)
                                    Image(systemName:"chevron.right").foregroundColor(HypouBrand.primary).accessibilityHidden(true)
                                }.frame(maxWidth:.infinity,minHeight:56,alignment:.leading)
                                 .contentShape(Rectangle())
                            }.buttonStyle(.plain)
                             .accessibilityIdentifier("explore.wish-matches.item."+item.itemId)
                            Divider()
                        }
                        if matches.phase == .failed {
                            Text("Não foi possível atualizar os matches.").foregroundColor(.secondary)
                            Button("Tentar novamente"){controller.wishMatches.retry()}
                                .frame(minHeight:44).accessibilityIdentifier("explore.wish-matches.retry")
                        } else if matches.phase == .loading {
                            ProgressView("Carregando…")
                        } else if matches.phase == .ready {
                            if matches.knownEmpty {
                                Text("Nenhum anúncio disponível agora.")
                            } else if matches.items.isEmpty {
                                Text("Nenhum anúncio confirmado agora.")
                                Button("Atualizar matches"){controller.wishMatches.open()}.frame(minHeight:44)
                            }
                            if matches.hasMore {
                                Button("Ver mais"){controller.wishMatches.more()}
                                    .frame(minHeight:44).accessibilityIdentifier("explore.wish-matches.more")
                            }
                        }
                    }
                }.padding()
            }.navigationTitle("Matches realizados").navigationBarTitleDisplayMode(.inline)
             .toolbar { ToolbarItem(placement:.cancellationAction) {
                 Button("Fechar"){showingWishMatches=false}
             }}
        }.navigationViewStyle(.stack)
    }

    private var productionFilters:some View {
        let openSaved:(()->Void)? = bookmarks.enabled ? {pendingSavedFromFilters=true;filters=false} : nil
        return ExploreBrandFilters(controller:controller,criteria:state.criteria,openSaved:openSaved)
    }

    @State private var feedGalleryIndex=0
    @State private var detailGalleryIndex=0
    @State private var photoAttempt=0
    private var presentationIsDetail:Bool{state.surface == .detail || state.surface == .seller}
    private var galleryIndex:Int{presentationIsDetail ? detailGalleryIndex : feedGalleryIndex}
    private func advanceGallery(by step:Int, pages:Int,id:String?) {
        guard !controller.state.accessDenied,pages>1, let id else{return}
        let current=controller.state
        if current.surface == .detail && current.surfacePhase == .ready && current.active?.id == id {
            detailGalleryIndex=(detailGalleryIndex+step+pages)%pages
        } else if current.surface == .feed && current.rows.first?.id == id {
            feedGalleryIndex=(feedGalleryIndex+step+pages)%pages
        }
    }
    private func currentlyPresenting(_ id:String)->Bool {
        let c=controller.state
        guard !c.accessDenied else{return false}
        if c.surface == .feed {return c.rows.first?.id == id}
        return c.surface == .detail && c.surfacePhase == .ready && c.active?.id == id
    }
    private func openInline(_ id:String) {
        guard controller.state.surface == .feed, currentlyPresenting(id) else{return}
        inlineDetailID=id;detailGalleryIndex=feedGalleryIndex
        controller.anchor(id:id,offset:0)
        controller.openListing(id:id)
    }
    // Re-check the controller at tap time; an old render or retired scope is not permission.
    private func emptyFeedReady(_ current:ExploreState,unfiltered:Bool)->Bool {
        let q=current.criteria
        return !current.accessDenied && current.surface == .feed && current.feedPhase == .ready &&
            current.rows.isEmpty && current.cursor == nil &&
            (!unfiltered || (q.categories.isEmpty && q.min == 0 && q.max < 0 && q.term.isEmpty && q.condition.isEmpty))
    }
    private var emptyActionCurrent:Bool {
        scenePhase == .active && emptyFeedReady(controller.state,unfiltered:true) && !filters &&
            !showingSaved && !showingWishMatches && shareSheet == nil && !loginPrompt
    }
    private func inviteFriends() {
        guard emptyActionCurrent,onCreateListing != nil,let link=URL(string:"https://app.hypou.app") else{return}
        controller.cancelFeedOffer()
        shareSheet=ExploreSystemShare(id:"hypou-invite",title:"Hypou — Troque seus itens",
            text:"Conheça o Hypou, o app de trocas inteligentes!",url:link,invite:true)
    }
    private var brandStage: some View {
        GeometryReader { geo in
            // Record the container insets before constructing the edge-to-edge stage.
            let top=geo.safeAreaInsets.top
            let bottom=geo.safeAreaInsets.bottom
            let height=geo.size.height+top+bottom
            // Keep the intended listing and its gallery mounted behind the existing seller route.
            let expanded=presentationIsDetail
            let ad=expanded ? state.active : state.rows.first
            let phase:ExploreVisualState = expanded
                ? (state.surface == .seller || state.surfacePhase == .ready ? .expanded : state.surfacePhase == .failed ? .error : state.surfacePhase == .missing ? .missing : .loading)
                : (ad != nil ? .compact : state.feedPhase == .failed ? .error : state.feedPhase == .idle || state.feedPhase == .loading ? .loading : .empty)
            let rawImages=ad?.imageUrls ?? []
            let selected=rawImages.indices.contains(galleryIndex) ? rawImages[galleryIndex] : rawImages.first
            let videoSelected=(ad?.video != nil && galleryIndex == rawImages.count)
            let useVideo=videoSelected && state.surface == .detail
            let raw=videoSelected ? (ad?.video?.poster ?? selected) : selected
            let url=raw.flatMap{URL(string:$0)}.flatMap{u in u.scheme=="https" && u.host != nil ? u : nil}
            let number=rawImages.count+(ad?.video == nil ? 0 : 1)
            let imageFrame = videoSelected ? nil : ad?.photoFrame(index:Int32(rawImages.indices.contains(galleryIndex) ? galleryIndex : 0))
            Group {
                if let url {
                    AsyncImage(url:url) { reply in
                        stageArt(ad:ad,phase:phase,photo:reply.image,top:top,bottom:bottom,pages:number,video:useVideo,photoIdentity:url.absoluteString,frame:imageFrame)
                            .overlay(alignment:.top){
                                if reply.error != nil {
                                    Button("Não foi possível carregar. Tentar novamente"){photoAttempt += 1}
                                        .font(HypouBrand.font(size:12,weight:.semibold)).padding(.horizontal,16).frame(minHeight:44)
                                        .background(Capsule().fill(.black.opacity(0.8))).foregroundColor(.white)
                                        .padding(.top,top+(wishMatchesEntry ? 112 : 88))
                                }
                            }
                    }.id(photoAttempt)
                } else {
                    let fixturePhoto=brandPreviewPhoto(ad:ad)
                    stageArt(ad:ad,phase:phase,photo:fixturePhoto,top:top,bottom:bottom,
                        pages:fixturePhoto == nil ? number : max(1,number),video:useVideo)
                }
            }
            .frame(width:geo.size.width,height:height)
            .overlay(alignment:.topLeading) {
                if wishMatchesEntry {
                    wishMatchesButton
                        .frame(maxWidth:max(1,geo.size.width-80),alignment:.leading)
                        .padding(.leading,16).padding(.top,top+52)
                }
            }
            .position(x:geo.size.width/2,y:(geo.size.height+bottom-top)/2)
        }
        .onChange(of:state.rows.first?.id){_ in feedGalleryIndex=0}
        .onChange(of:state.active?.id){id in
            if let id,id != inlineDetailID {detailGalleryIndex=0;inlineDetailID=nil}
        }
    }
    private func stageArt(ad:ExploreAd?,phase:ExploreVisualState,photo:Image?,top:CGFloat,bottom:CGFloat,pages:Int,video:Bool,photoIdentity:String?=nil,frame:ExplorePhotoFrame?=nil)->some View {
        let info=ad.map { row in
            ExploreVisualItem(title:row.name,money:ExploreRules.shared.formatCents(cents:row.cents),category:row.category,
                condition:brandCondition(row.condition),location:row.location,description:row.bodyText,
                matchLabel:row.compatibility?.label,matchImage:(row.compatibility?.thumbnail).flatMap { URL(string:$0) })
        }
        let favorites=ad.map{bookmarks.ids.contains($0.id)} ?? false
        let q = state.criteria
        let activeFilters = !q.categories.isEmpty || q.min>0 || q.max>=0 || !q.term.isEmpty || !q.condition.isEmpty
        let emptyControls=ExploreEmptyControls(activeFilters:activeFilters,hasMore:state.cursor != nil,
            audience:onCreateListing != nil ? .member : onGuestAccount != nil ? .guest : .unspecified)
        let clip:AnyView?
        if video && phase == .expanded,let movie=ad?.video {clip=AnyView(NativeExploreVideo(clip:movie,visible:scenePhase == .active))}
        else {clip=nil}
        return ExploreLegacyArt(phase:phase,value:info,photo:photo,emptyImage:brandEmptyAsset,top:top,bottom:bottom,
            page:min(galleryIndex,max(0,pages-1)),pages:pages,saved:favorites,filtersActive:activeFilters,
            allowFilter:phase == .compact, allowBookmark:!state.accessDenied,
            bookmarkDisabled:bookmarks.busyId != nil || bookmarks.phase == .loading,
            bookmarkUnavailable:bookmarks.phase == .failed,
            compactAction:{
                if controller.state.surface == .detail {controller.back()}
                else if let id=ad?.id {openInline(id)}
            },
            previousPhoto:{advanceGallery(by:-1,pages:pages,id:ad?.id)},
            nextPhoto:{advanceGallery(by:1,pages:pages,id:ad?.id)},
            dislike:{
                if let id=ad?.id,controller.state.surface == .feed, currentlyPresenting(id) {controller.dismiss(id:id)} // unchanged local action
            },
            like:{
                guard let id=ad?.id,currentlyPresenting(id) else{return}
                guard scenePhase == .active, controller.state.offerPhase != .loading, !filters, !showingSaved, !showingWishMatches, shareSheet == nil, !loginPrompt else{return}
                if controller.state.surface == .feed {
                    controller.requestFeedOffer(id:id,ready:{ ad in
                        if scenePhase == .active && !filters && !showingSaved && !showingWishMatches && shareSheet == nil && !loginPrompt && currentlyPresenting(ad.id) {onOffer?(ad)}
                    },guest:{ a in
                        if let onGuestOffer {onGuestOffer(a)} else {loginMessage="Entre na sua conta para fazer uma proposta.";loginPrompt=true}
                    })
                } else if controller.state.surface == .detail {
                    controller.requestOffer(ready:{ onOffer?($0) },guest:{ a in
                        if let onGuestOffer {onGuestOffer(a)} else {loginMessage="Entre na sua conta para fazer uma proposta.";loginPrompt=true}
                    })
                }
            },
            bookmark:{
                guard let id=ad?.id,currentlyPresenting(id) else{return}
                let savedState=controller.savedItems.state
                guard savedState.busyId == nil && savedState.phase != .loading else{return}
                if savedState.enabled {controller.toggleSaved(id:id)}
                else {controller.cancelFeedOffer();loginMessage="Entre na sua conta para salvar anúncios.";loginPrompt=true}
            },
            share:{
                guard let id=ad?.id,currentlyPresenting(id),let item=ExploreItemSharing.shared.current(controller:controller,id:id),
                      let url=URL(string:item.url) else{return}
                controller.cancelFeedOffer();shareSheet=ExploreSystemShare(id:item.itemId,title:item.title,text:item.text,url:url)
            },
            filters:{ if controller.state.surface == .feed && !controller.state.accessDenied {controller.cancelFeedOffer();filters=true} },
            refresh:{ if controller.state.surface == .feed {controller.refresh();refreshWishMatches()} },
            seller: phase == .expanded ? { offset in
                guard let id=ad?.id,currentlyPresenting(id) else{return}
                controller.requestSeller(detailOffset:offset) { ad in
                    if let onGuestSeller {onGuestSeller(ad)} else {loginMessage="Entre na sua conta para ver o perfil do anunciante.";loginPrompt=true}
                }
            } : nil,
            retry:{controller.retry()},
            secondary:{
                let current=controller.state
                if current.surface == .detail {controller.back()}
                else if phase == .empty && emptyControls.offersAccountAction {
                    guard emptyActionCurrent else{return}
                    if let onCreateListing {onCreateListing()}
                    else if let onGuestAccount {onGuestAccount(true)}
                } else if current.surface == .feed && !current.accessDenied {
                    if phase == .empty && current.rows.isEmpty && current.cursor != nil {controller.more()}
                    else if phase != .empty || current.rows.isEmpty {filters=true}
                }
            },
            secondaryTitle: state.surface == .detail ? "Continuar explorando" : phase == .empty ? emptyControls.title : "Ajustar filtros",
            emptyHelp:emptyControls.help,
            emptyClear:phase == .empty && state.surface == .feed && !state.accessDenied && emptyControls.canClear ? {
                let current=controller.state
                guard current.surface == .feed, current.feedPhase == .ready, current.rows.isEmpty, current.cursor == nil, !current.accessDenied else{return}
                _ = controller.filters(term:"",categories:[],minimum:"",maximum:"",condition:"",order:"recent")
            } : nil,
            emptyAlternateTitle:phase == .empty && emptyControls.offersAccountAction ? emptyControls.alternate : nil,
            emptyAlternate:{
                guard emptyActionCurrent else{return}
                if onCreateListing != nil {inviteFriends()}
                else if let onGuestAccount {onGuestAccount(false)}
            },
            showTrade:phase == .expanded && (onOffer != nil || onGuestOffer != nil), offerEnabled:state.offerPhase != .loading,
            tradeTitle:state.offerPhase == .loading ? "Verificando anúncio…" : "Fazer proposta",
            footer:phase == .error && state.surface == .detail ? "Não foi possível abrir este anúncio." : "",
            actionError: (phase == .compact || phase == .expanded) && state.offerPhase == .failed ? "Não foi possível verificar o anúncio. Tente fazer a proposta novamente." : phase == .compact && state.offerPhase == .loading ? "Verificando anúncio…" : bookmarks.message,
            compactRetry: phase == .compact && state.feedPhase == .failed,
            videoOverlay:clip,photoIdentity:photoIdentity,photoFrame:frame)
    }
    // Only the explicit DEBUG fixture can use this offline photo: White bicycle.jpg
    // by Fasalul Abid Shj, CC0 1.0 (https://commons.wikimedia.org/wiki/File:White_bicycle.jpg).
    // Missing live listing media must remain missing, never substituted.
    private func brandPreviewPhoto(ad:ExploreAd?)->Image? {
        #if DEBUG
        guard demo,brandFixture,ad?.id=="bike",let image=UIImage(named:"ExploreFixtureBike") else{return nil}
        return Image(uiImage:image)
        #else
        return nil
        #endif
    }
    private var brandEmptyAsset:Image? {
        guard let ui=UIImage(named:"ExploreEmptyChest") else{return nil}
        return Image(uiImage:ui)
    }
    private func brandCondition(_ value:String)->String {
        switch value.lowercased(){
        case "new":return "Novo"
        case "used":return "Usado"
        case "like_new","semi-novo":return "Semi-novo"
        default:return value
        }
    }

    private var watchedItem:String? {
        state.surface == .feed ? (visibleAnchor?.0 ?? state.rows.first?.id) : state.active?.id
    }
    private var watchKey:String { (scenePhase == .active ? "active:" : "paused:") + (watchedItem ?? "") }
    private var feed: some View {
        let anchorTarget=controller.restoreViewport()
        return VStack(alignment: .leading,spacing: 8) {
            HStack { Text("Explorar").font(.largeTitle.bold()); Spacer()
                if !demo && bookmarks.enabled {
                    Button { savedAnchor=nil;controller.savedItems.openCatalog();showingSaved=true } label: {
                        Image(systemName:"bookmark").frame(minWidth:44,minHeight:44)
                    }.accessibilityLabel("Itens salvos").accessibilityIdentifier("explore.saved")
                }
                ExploreFilterButton { filters = true }
            }
            if !bookmarks.message.isEmpty { Text(bookmarks.message).font(.caption).accessibilityIdentifier("explore.bookmark.error") }
            if demo { Text("Dados de demonstração").font(.caption) }
            HStack {
                TextField("Buscar anúncios",text:$term).textFieldStyle(.roundedBorder).submitLabel(.search).onSubmit { controller.search(value: term) }
                Button("Buscar") { controller.search(value: term) }
            }
            ScrollViewReader { proxy in
            ScrollView {
                LazyVStack(alignment:.leading,spacing:14) {
                    if state.feedPhase == .loading { ProgressView("Carregando…") }
                    if state.feedPhase == .failed {
                        Text(state.accessDenied ? "Acesso não confirmado. Entre novamente ou tente atualizar." : state.rows.isEmpty ? "Não foi possível carregar os anúncios." : "Sem atualização. Mostrando os anúncios já carregados.")
                        Button("Tentar novamente") { controller.retry() }
                    }
                    if state.feedPhase == .ready && state.rows.isEmpty { Text("Nenhum anúncio por aqui.") }
                    ForEach(state.rows, id: \.id) { item in
                        VStack(alignment:.leading) {
                            Button {
                                controller.anchor(id: visibleAnchor?.0 ?? item.id,offset: visibleAnchor?.1 ?? 0)
                                controller.openListing(id:item.id)
                            } label: {
                                ExploreListingLabel(name:item.name,price:ExploreRules.shared.formatCents(cents:item.cents),
                                    category:item.category,location:item.location) {
                                    if let raw=item.imageUrls.first, let url=URL(string:raw),url.scheme=="https",url.host != nil {
                                        AsyncImage(url:url) { phase in
                                            if let img=phase.image { img.resizable().scaledToFill() }
                                            else if phase.error != nil { Label("Foto indisponível",systemImage:"photo") }
                                            else { ProgressView() }
                                        }
                                    } else { ExploreNoPhoto() }
                                }
                            }.buttonStyle(.plain).accessibilityIdentifier("explore.item." + item.id)
                            HStack {
                                Button("Não tenho interesse") { controller.dismiss(id:item.id) }.frame(minHeight:44)
                                Spacer()
                                bookmarkButton(item.id)
                                shareButton(item.id)
                            }.padding(.horizontal,14)
                        }.background(Color(uiColor:.secondarySystemBackground))
                         .clipShape(RoundedRectangle(cornerRadius:18,style:.continuous))
                         .id(item.id)
                         .overlay(alignment:.topLeading) {
                             if let target=anchorTarget, target.id==item.id {
                                 Color.clear.frame(width:1,height:1)
                                    .id("explore.anchor." + item.id)
                                    .padding(.top,CGFloat(target.offset)).allowsHitTesting(false).accessibilityHidden(true)
                             }
                         }
                         .background(GeometryReader { proxy in
                             Color.clear.preference(key: FeedPositions.self, value: [item.id: proxy.frame(in: .named("exploreFeed"))])
                         })
                    }
                    if state.cursor != nil && state.feedPhase == .ready { Button("Ver mais anúncios") { controller.more() }.accessibilityIdentifier("explore.next-page") }
                }
            }.accessibilityIdentifier("explore.feed").coordinateSpace(name: "exploreFeed")
             .onPreferenceChange(FeedPositions.self) { frames in
                 guard state.surface == .feed,
                       let first = frames.filter({ $0.value.maxY > 0 }).min(by: { $0.value.minY < $1.value.minY }) else { return }
                 visibleAnchor = (first.key, Int32(clamping: Int(max(0,-first.value.minY))))
             }
             .refreshable { controller.refresh() }
             .onChange(of:state.surface) { value in
                 if value == .feed { restore(proxy) }
             }
             .onAppear { restore(proxy) }
            }
        }.padding()
    }
    private func restore(_ proxy:ScrollViewProxy) {
        guard let target=controller.restoreViewport() else {return}
        // When the original view stayed mounted, do not perturb a correct fractional offset.
        if let current=visibleAnchor,current.0==target.id,abs(current.1-target.offset)<=1 {return}
        proxy.scrollTo(target.id,anchor:.top)
        DispatchQueue.main.async {
            guard controller.state.surface == .feed, controller.restoreViewport()?.id == target.id else {return}
            proxy.scrollTo("explore.anchor." + target.id,anchor:.top)
        }
    }
    @ViewBuilder private func bookmarkButton(_ id:String) -> some View {
        if !demo && !state.accessDenied {
            Button {
                if bookmarks.enabled {controller.toggleSaved(id:id)}
                else {loginMessage="Entre na sua conta para salvar anúncios.";loginPrompt=true}
            } label: {
                Image(systemName:bookmarks.phase == .failed ? "arrow.clockwise" : bookmarks.ids.contains(id) ? "bookmark.fill" : "bookmark")
                    .frame(minWidth:44,minHeight:44)
            }
            .disabled(bookmarks.busyId != nil || bookmarks.phase == .loading)
            .accessibilityLabel(bookmarks.phase == .failed ? "Atualizar itens salvos" : bookmarks.ids.contains(id) ? "Remover dos itens salvos" : "Salvar item")
            .accessibilityIdentifier("explore.bookmark." + id)
        }
    }
    private var savedList: some View {
        NavigationView {
            ScrollViewReader { reader in
                List {
                    if !bookmarks.message.isEmpty { Text(bookmarks.message) }
                    if bookmarks.phase == .failed || bookmarks.catalogPhase == .failed {
                        Button("Atualizar itens salvos") {controller.savedItems.refresh()}
                    } else if bookmarks.catalogPhase == .ready && bookmarks.catalog.isEmpty {
                        Text("Nenhum anúncio ativo nos seus salvos.")
                    } else if bookmarks.catalogPhase == .loading || bookmarks.catalogPhase == .idle {ProgressView("Carregando salvos…")}
                    ForEach(bookmarks.catalog,id:\.id){ ad in
                        HStack {
                            Button {
                                savedAnchor=ad.id
                                controller.openSavedListing(id:ad.id)
                                if controller.state.surface == .detail {returnToSaved=true;showingSaved=false}
                            } label: {
                                VStack(alignment:.leading) {Text(ad.name).font(.headline);Text(ExploreRules.shared.formatCents(cents:ad.cents))}
                            }.buttonStyle(.borderless)
                             .accessibilityIdentifier("explore.saved.item." + ad.id)
                            Spacer()
                            bookmarkButton(ad.id).buttonStyle(.borderless)
                        }.id(ad.id)
                    }
                }.onChange(of:bookmarks.catalogPhase){ phase in if phase == .ready,let id=savedAnchor {reader.scrollTo(id,anchor:.center)} }
            }.navigationTitle("Itens salvos").toolbar {
                ToolbarItem(placement:.cancellationAction){Button("Fechar"){showingSaved=false}}
            }
        }.navigationViewStyle(.stack)
    }
    @ViewBuilder private func shareButton(_ id:String) -> some View {
        if !demo, ExploreItemSharing.shared.current(controller:controller,id:id) != nil {
            Button {
                // Re-read at tap time: do not keep an activity payload from an earlier account or listing.
                guard let item=ExploreItemSharing.shared.current(controller:controller,id:id),
                      let url=URL(string:item.url) else {return}
                shareSheet=ExploreSystemShare(id:item.itemId,title:item.title,text:item.text,url:url)
            } label: {
                Image(systemName:"square.and.arrow.up").frame(minWidth:44,minHeight:44)
            }.accessibilityLabel("Compartilhar item").accessibilityIdentifier("explore.share." + id)
        }
    }
    private var detail: some View {
        VStack(alignment:.leading,spacing:12) {
            Button("Voltar") { controller.back() }.accessibilityIdentifier("explore.back.detail")
            if state.surface == .seller || state.surfacePhase == .ready {
                if let item=state.active {
                    ScrollView {
                        VStack(alignment:.leading, spacing:12) {
                            Text(item.name).font(.largeTitle.bold()).accessibilityIdentifier("explore.detail." + item.id)
                            ForEach(Array(item.imageUrls.enumerated()),id: \.offset) { _, url in image(url) }
                            if let clip=item.video { NativeExploreVideo(clip:clip,visible:state.surface == .detail && scenePhase == .active) }
                            Text(ExploreRules.shared.formatCents(cents:item.cents)); Text(item.category); Text(item.location)
                            Text(item.bodyText).textSelection(.enabled)
                            HStack { bookmarkButton(item.id);shareButton(item.id) }
                            Button("Ver perfil do anunciante") { controller.requestSeller(detailOffset:detailY) { ad in
                                if let onGuestSeller {onGuestSeller(ad)} else {loginMessage="Entre na sua conta para ver o perfil do anunciante.";loginPrompt=true}
                            } }.accessibilityIdentifier("explore.seller.open")
                            if onOffer != nil || onGuestOffer != nil {
                                Button(state.offerPhase == .loading ? "Verificando anúncio…" : "Fazer proposta") {
                                    controller.requestOffer(ready:{ onOffer?($0) },guest:{ ad in
                                        if let onGuestOffer { onGuestOffer(ad) } else { loginMessage="Entre na sua conta para fazer uma proposta.";loginPrompt=true }
                                    })
                                }.disabled(state.offerPhase == .loading).accessibilityIdentifier("explore.offer")
                            }
                            if state.offerPhase == .failed { Text("Não foi possível verificar o anúncio. Tente fazer a proposta novamente.") }
                        }.frame(maxWidth:.infinity,alignment:.leading)
                         .background(GeometryReader { proxy in
                             Color.clear.preference(key: DetailY.self, value: proxy.frame(in:.named("exploreDetail")).minY)
                         })
                    }.coordinateSpace(name:"exploreDetail").onPreferenceChange(DetailY.self) { y in
                        if state.surface == .detail { detailY = Int32(clamping:Int(max(0,-y))) }
                    }
                }
            } else { loadStatus("Anúncio indisponível.") }
            Spacer(minLength:0)
        }.padding().frame(maxWidth:.infinity,alignment:.leading).background(Color(uiColor:.systemBackground))
    }
    private var seller: some View {
        VStack(alignment:.leading, spacing:12) {
            Button("Voltar") { controller.back() }.accessibilityIdentifier("explore.back.seller")
            ScrollView { VStack(alignment:.leading,spacing:12) {
            if let seller = state.seller, state.surfacePhase == .ready {
                Text(seller.name).font(.largeTitle.bold()).accessibilityIdentifier("explore.seller." + seller.id); Text(seller.location); Text(seller.bio)
                if let summary=state.reputation {
                    Text(summary.label())
                    if let n=summary.completed?.intValue { Text(n==1 ? "1 troca" : "\(n) trocas") }
                }
                if state.reputationPhase == .failed { Button("Tentar carregar resumo das avaliações"){controller.retryReputation()} }
                if state.reputationPhase == .loading { Text("Carregando resumo…") }
            } else { loadStatus("Perfil indisponível.") }
            }.frame(maxWidth:.infinity,alignment:.leading) }
            Spacer(minLength:0)
        }.padding().frame(maxWidth:.infinity,alignment:.leading).background(Color(uiColor:.systemBackground))
    }
    @ViewBuilder private func loadStatus(_ missing:String) -> some View {
        if state.surfacePhase == .missing { Text(missing) }
        else if state.surfacePhase == .failed { Text("Não foi possível carregar."); Button("Tentar novamente"){ controller.retry() } }
        else { ProgressView("Carregando…") }
    }
    @ViewBuilder private func image(_ raw:String) -> some View {
        if let url=URL(string:raw),url.scheme=="https",url.host != nil {
            AsyncImage(url:url){ phase in
                if let img=phase.image { img.resizable().scaledToFit() }
                else if phase.error != nil { Label("Foto indisponível",systemImage:"photo") }
                else { ProgressView() }
            }.frame(maxWidth:.infinity).frame(height:164)
        }
    }
}

private struct KMPExploreFilters: View {
    @Environment(\.dismiss) var dismiss
    let controller:ExploreController
    let criteria:ExploreCriteria
    @State var category:Set<String>
    @State var minimum:String
    @State var maximum:String
    @State var condition:String
    @State var order:String
    @State var invalid = false
    init(controller: ExploreController,criteria: ExploreCriteria) {
        self.controller=controller; self.criteria=criteria
        _category=State(initialValue:criteria.categories)
        _minimum=State(initialValue:criteria.min == 0 ? "" : ExploreRules.shared.formatCents(cents:criteria.min))
        _maximum=State(initialValue:criteria.max < 0 ? "" : ExploreRules.shared.formatCents(cents:criteria.max))
        _condition=State(initialValue:criteria.condition); _order=State(initialValue:criteria.order)
    }
    var body:some View {
        NavigationView {
            Form {
                Section("Categorias") {
                    ForEach(ExploreRules.shared.categories,id:\.self){ value in
                        Toggle(value,isOn:Binding(get:{category.contains(value)},set:{ if $0 {category.insert(value)} else {category.remove(value)} }))
                    }
                }
                Section("Faixa de valor") { TextField("Mínimo",text:$minimum).keyboardType(.decimalPad); TextField("Máximo",text:$maximum).keyboardType(.decimalPad) }
                Picker("Condição",selection:$condition) {
                    Text("Todas").tag(""); Text("Novo").tag("new");Text("Seminovo").tag("like_new");Text("Usado").tag("used");Text("Bem usado").tag("worn")
                }
                Picker("Ordem",selection:$order){Text("Recentes").tag("recent");Text("Menor valor").tag("price_asc");Text("Maior valor").tag("price_desc")}
                if invalid { Text("Confira a faixa de valores.").foregroundColor(.red) }
            }.navigationTitle("Filtros").navigationBarTitleDisplayMode(.inline).toolbar {
                ToolbarItem(placement:.cancellationAction){Button("Cancelar"){dismiss()}}
                ToolbarItem(placement:.confirmationAction){Button("Aplicar"){
                    if controller.filters(term:criteria.term,categories:Array(category),minimum:minimum,maximum:maximum,condition:condition,order:order){dismiss()} else {invalid=true}
                }}
            }
        }.navigationViewStyle(.stack)
    }
}

private struct FeedPositions: PreferenceKey {
    static let defaultValue: [String:CGRect] = [:]
    static func reduce(value: inout [String:CGRect],nextValue:()->[String:CGRect]) {
        value.merge(nextValue(),uniquingKeysWith:{ _,new in new })
    }
}
private struct DetailY: PreferenceKey {
    static let defaultValue = CGFloat.zero
    static func reduce(value: inout CGFloat,nextValue:()->CGFloat) { value = nextValue() }
}

private struct ExploreSettings:Codable,Equatable {let categories:[String];let minimum:String;let maximum:String}

private struct NativeExploreVideo: View {
    let clip:ExploreVideo
    let visible:Bool
    @State private var player:AVPlayer?
    @State private var failed=false
    var body:some View {
        VStack {
            if let player {
                VideoPlayer(player:player).frame(height:190)
                    .onReceive(NotificationCenter.default.publisher(for:.AVPlayerItemDidPlayToEndTime,object:player.currentItem)) { _ in
                        if visible { player.seek(to:.zero); player.play() }
                    }
                    .onReceive(NotificationCenter.default.publisher(for:.AVPlayerItemFailedToPlayToEndTime,object:player.currentItem)) { _ in
                        stop(); failed=true
                    }
                Button("Fechar vídeo"){ stop() }
            } else {
                if let poster=clip.poster,let url=URL(string:poster),url.scheme=="https" {
                    AsyncImage(url:url) { img in img.resizable().scaledToFit() } placeholder:{ Color.clear }
                        .frame(maxHeight:130).accessibilityHidden(true)
                }
                Button(failed ? "Tentar reproduzir o vídeo" : "Reproduzir vídeo") {
                    guard visible,let url=URL(string:clip.source),url.scheme=="https",url.user==nil else {return}
                    failed=false
                    let p=AVPlayer(url:url); p.isMuted=true; player=p; p.play()
                }.accessibilityIdentifier("explore.video.play")
            }
        }.onChange(of:visible) { if !$0 {stop()} }.onDisappear{ stop() }
    }
    private func stop(){ player?.pause();player?.replaceCurrentItem(with:nil);player=nil }
}

private struct ExploreSystemShare: Identifiable {
    let id:String
    let title:String
    let text:String
    let url:URL
    var invite:Bool=false
}
/// Only when tapped, never chooses a recipient or sends automatically; cancel dismisses normally.
private struct NativeExploreShareSheet: UIViewControllerRepresentable {
    let share:ExploreSystemShare
    func makeUIViewController(context:Context) -> UIActivityViewController {
        UIActivityViewController(activityItems:[ExploreShareMessage(share.title,share.text),share.url],applicationActivities:nil)
    }
    func updateUIViewController(_ uiViewController:UIActivityViewController,context:Context) {}
}
private final class ExploreShareMessage:NSObject,UIActivityItemSource {
    let subject:String
    let message:String
    init(_ subject:String,_ message:String){self.subject=subject;self.message=message}
    func activityViewControllerPlaceholderItem(_ activityViewController:UIActivityViewController)->Any {message}
    func activityViewController(_ activityViewController:UIActivityViewController,itemForActivityType activityType:UIActivity.ActivityType?)->Any? {message}
    func activityViewController(_ activityViewController:UIActivityViewController,subjectForActivityType activityType:UIActivity.ActivityType?)->String {subject}
}

// MARK: - React 839519f presentation (not a new domain or a WebView)
struct ExploreVisualItem {
    let title:String
    let money:String
    let category:String
    let condition:String
    let location:String
    let description:String
    var sellerName:String?=nil
    var matchLabel:String?=nil
    var matchImage:URL?=nil
}

enum ExploreVisualState:Equatable { case compact, expanded, loading, empty, error, missing }

// BEGIN empty controls policy (pure, separately checkable on Linux)
struct ExploreEmptyControls {
    enum Audience {case unspecified,guest,member}
    let activeFilters:Bool
    let hasMore:Bool
    var audience:Audience = .unspecified
    var offersAccountAction:Bool {!activeFilters && !hasMore && audience != .unspecified}
    var title:String {
        if hasMore {return "Ver mais anúncios"}
        if offersAccountAction {return audience == .member ? "Cadastrar meu item" : "Criar conta grátis"}
        return "Ajustar filtros"
    }
    var alternate:String {audience == .member ? "Convidar amigos" : "Já tenho conta"}
    var canClear:Bool {activeFilters && !hasMore}
    var help:String {
        if hasMore {return "Confira mais anúncios disponíveis."}
        if activeFilters {return "Não encontramos itens com esses filtros. Ajuste interesses ou faixa de valor."}
        if audience == .member {return "Seja o primeiro a cadastrar um item ou convide amigos!"}
        if audience == .guest {return "Crie sua conta e seja o primeiro a cadastrar um item!"}
        // Never promise registration or sharing that this surface cannot perform.
        return "Não encontramos outros itens para exibir. Você pode ajustar os filtros."
    }
}
// END empty controls policy

struct ExploreLegacyArt: View {
    let phase:ExploreVisualState
    let value:ExploreVisualItem?
    let photo:Image?
    let emptyImage:Image?
    let top:CGFloat
    let bottom:CGFloat
    let page:Int
    let pages:Int
    let saved:Bool
    let filtersActive:Bool
    var allowFilter:Bool=true
    var allowBookmark:Bool=true
    var bookmarkDisabled:Bool=false
    var bookmarkUnavailable:Bool=false
    var compactAction:()->Void={}
    var previousPhoto:()->Void={}
    var nextPhoto:()->Void={}
    var dislike:()->Void={}
    var like:()->Void={}
    var bookmark:()->Void={}
    var share:()->Void={}
    var filters:()->Void={}
    var refresh:()->Void={}
    var seller:((Int32)->Void)?=nil
    var retry:()->Void={}
    var secondary:()->Void={}
    var secondaryTitle:String=""
    var emptyHelp:String="Não encontramos outros itens para exibir."
    var emptyClear:(()->Void)?=nil
    var emptyAlternateTitle:String?=nil
    var emptyAlternate:()->Void={}
    var showTrade:Bool=false
    var offerEnabled:Bool=true
    var tradeTitle:String="Fazer proposta"
    var footer:String=""
    var actionError:String=""
    var compactRetry:Bool=false
    var videoOverlay:AnyView?=nil
    var photoIdentity:String?=nil
    var photoFrame:ExplorePhotoFrame?=nil
    @ScaledMetric(relativeTo:.title2) private var compactTitleSize:CGFloat=24
    @ScaledMetric(relativeTo:.title3) private var compactPriceSize:CGFloat=22
    @ScaledMetric(relativeTo:.caption) private var compactCaptionSize:CGFloat=12
    @ScaledMetric(relativeTo:.title2) private var detailPriceSize:CGFloat=24
    @Environment(\.dynamicTypeSize) private var typeSize
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @Environment(\.accessibilityReduceMotion) private var reduceMotion
    @GestureState private var drag:CGFloat=0
    @State private var detailOffset:Int32=0
    @State private var panelContentHeight:CGFloat=0
    @State private var compactInfoHeight:CGFloat=0
    private let background=Color(red:0.11,green:0.11,blue:0.11)
    private let stage=Color(red:16/255.0,green:18/255.0,blue:19/255.0)
    private let primary=Color(red:15/255.0,green:230/255.0,blue:223/255.0)
    private let flop=Color(red:1,green:41/255.0,blue:144/255.0)
    private let white=Color.white
    private var panel:Color { .black.opacity(reduceTransparency ? 0.96 : 0.64) }
    var body: some View {
        GeometryReader { geo in
            ZStack {
                background
                if let value, phase == .compact || phase == .expanded {
                    media(size:geo.size,expanded:phase == .expanded)
                    if let videoOverlay {videoOverlay.frame(width:geo.size.width,height:geo.size.height).clipped()}
                    topScrim(height:geo.size.height)
                    if phase == .expanded {detailScrim(height:geo.size.height)}
                    if phase == .compact && pages > 1 {
                        dots(width:geo.size.width)
                            .frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.top).padding(.top,top+4.8)
                    }
                    toolbar.frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.topTrailing)
                        .padding(.top,top+8).padding(.trailing,12)
                    if phase == .compact {
                        if let name=value.sellerName,let seller {
                            owner(name,action:{seller(0)}).frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.topLeading)
                                .padding(.top,top+5).padding(.leading,16)
                        }
                        compactInfo(value)
                            .background(GeometryReader { info in
                                Color.clear.preference(key:ExploreCompactInfoHeight.self,value:info.size.height)
                            })
                            .frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.bottomLeading)
                            .padding(.horizontal,20).padding(.bottom,bottom+ExploreCompactGeometry.infoBottom)
                        actions.frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.bottom).padding(.bottom,bottom+84)
                        if !actionError.isEmpty {
                            Text(actionError).font(HypouBrand.font(size:12,weight:.semibold))
                                .padding(8).background(Capsule().fill(.black.opacity(0.75))).padding(.horizontal,52)
                                .frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.top).padding(.top,top+58)
                                .allowsHitTesting(false).accessibilityIdentifier("explore.action.error")
                        }
                        if compactRetry {
                            Button("Tentar carregar mais itens",action:retry)
                                .font(HypouBrand.font(size:12,weight:.semibold)).foregroundColor(primary)
                                .padding(.horizontal,16).frame(minHeight:44)
                                .background(Capsule().fill(background))
                                .accessibilityIdentifier("explore.next-page.retry")
                                .frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.top)
                                .padding(.top,top+(actionError.isEmpty ? 56 : 102))
                                .padding(.horizontal,62)
                        }
                    } else {
                        expandedPanel(value,maxHeight:geo.size.height*0.58)
                            .frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.bottom)
                            .padding(.horizontal,12).padding(.bottom,bottom+72)
                    }
                } else {
                    ScrollView {
                        message.frame(maxWidth:.infinity)
                            .frame(minHeight:max(0,geo.size.height-top-bottom-96))
                            .padding(.horizontal,24)
                    }.padding(.top,top).padding(.bottom,bottom+96)
                }
            }
            .clipped()
            .foregroundColor(white)
        }
        .onPreferenceChange(ExploreCompactInfoHeight.self) { height in
            if height.isFinite && height>0 && abs(compactInfoHeight-height)>0.5 {compactInfoHeight=height}
        }
    }
    private func media(size:CGSize,expanded:Bool)->some View {
        let estimatedInfo=compactTitleSize*1.12+compactPriceSize+compactCaptionSize+6+14+16
        let layout=ExploreCompactGeometry(stage:size,top:top,bottom:bottom,
            infoHeight:compactInfoHeight>0 ? compactInfoHeight : estimatedInfo)
        return ZStack(alignment:.top) {
            stage
            if let photo {
                if !reduceTransparency && !expanded {ExplorePhotoAmbient(photo:photo,size:size)}
                if expanded {
                    ExploreExpandedPhoto(photo:photo,size:size,
                        x:CGFloat(photoFrame?.x ?? 50)/100,y:CGFloat(photoFrame?.y ?? 50)/100,
                        scale:CGFloat(photoFrame?.scale ?? 1))
                        .id(photoIdentity).accessibilityHidden(true)
                } else {
                    ExploreCompactPhoto(photo:photo,layout:layout,scale:CGFloat(photoFrame?.scale ?? 1))
                        .id(photoIdentity).accessibilityHidden(true)
                }
            } else {
                Image(systemName:"photo").font(.system(size:58)).foregroundColor(.white.opacity(0.10))
                    .frame(maxWidth:.infinity,maxHeight:.infinity)
                    .accessibilityHidden(true)
            }
        }
        .frame(width:size.width,height:size.height)
        .clipped()
        .contentShape(Rectangle())
        .onTapGesture {
            if expanded && pages>1 {nextPhoto()}
            else if !expanded {compactAction()}
        }
        .gesture(DragGesture(minimumDistance:12).updating($drag){gesture,x,_ in
            if !expanded && !reduceMotion && abs(gesture.translation.width)>abs(gesture.translation.height){x=gesture.translation.width}
        }.onEnded{gesture in
            guard !expanded else{return}
            if gesture.translation.height > 90 && gesture.translation.height > abs(gesture.translation.width){refresh();return}
            guard abs(gesture.translation.width)>abs(gesture.translation.height) else{return}
            let x=gesture.translation.width
            let projected=gesture.predictedEndTranslation.width
            if x > 80 || (x>12 && projected>160){like()}
            else if x < -80 || (x < -12 && projected < -160){dislike()}
        })
        .offset(x:reduceMotion ? 0 : drag*0.15)
    }
    private func topScrim(height:CGFloat)->some View {
        LinearGradient(colors:[.black.opacity(0.22),.clear],startPoint:.top,endPoint:.bottom)
            .frame(height:min(height*0.26,238))
            .frame(maxHeight:.infinity,alignment:.top)
            .allowsHitTesting(false).accessibilityHidden(true)
    }
    private func detailScrim(height:CGFloat)->some View {
        // CSS dark edge fade, approximated without a second blurred photo.
        let ink=Color(red:9/255.0,green:14/255.0,blue:22/255.0)
        return LinearGradient(stops:[
            .init(color:.clear,location:0),
            .init(color:ink.opacity(0.17),location:0.48),
            .init(color:.black.opacity(0.58),location:1)
        ],startPoint:.top,endPoint:.bottom)
        .frame(height:height*0.72).frame(maxHeight:.infinity,alignment:.bottom)
        .allowsHitTesting(false).accessibilityHidden(true)
    }
    private func dots(width:CGFloat)->some View {
        let visible=ExploreGalleryTrack.window(total:pages,active:page,viewport:width)
        return Button(action:nextPhoto) {
            HStack(spacing:0) {
                ForEach(visible,id:\.self) { index in
                    Capsule().fill(white.opacity(index==page ? 1 : 0.4))
                        .frame(width:index==page ? 14 : 4,height:4)
                        .frame(width:index==page ? 14 : 10)
                }
            }.padding(.horizontal,4)
             .frame(height:10)
             .hypouNativeGlass(in:Capsule(),tint:.black.opacity(0.22),interactive:true) {
                 Capsule().fill(.black.opacity(0.4)).frame(height:10)
             }
             .frame(minWidth:44,minHeight:44)
             .contentShape(Rectangle())
        }.buttonStyle(.plain)
         .accessibilityLabel("Fotos do item: \(page+1) de \(pages). Próxima foto")
         .accessibilityAction(named:Text("Foto anterior")) {previousPhoto()}
         .accessibilityIdentifier("explore.gallery.next")
    }
    private var toolbar:some View {
        HypouNativeGlassCluster(spacing:4) {
            VStack(spacing:0) {
                if allowBookmark {
                    tool(bookmarkUnavailable ? "Atualizar itens salvos" : saved ? "Remover dos itens salvos" : "Salvar item",
                        id:"explore.bookmark",glyph:bookmarkUnavailable ? "arrow.clockwise" : saved ? "bookmark.fill" : "bookmark",
                        highlight:saved,disabled:bookmarkDisabled,action:bookmark)
                }
                tool("Compartilhar item",id:"explore.share",glyph:"network",action:share)
                if allowFilter {
                    tool("Configurar interesses",id:"explore.filter",glyph:"slider.horizontal.3",highlight:false,dot:filtersActive,action:filters)
                }
            }
        }
    }
    private func tool(_ title:String,id:String,glyph:String,highlight:Bool=false,dot:Bool=false,disabled:Bool=false,action:@escaping ()->Void)->some View {
        Button(action:action){
            ZStack(alignment:.topTrailing) {
                ZStack {
                    if glyph=="network" {
                        ExploreShareGlyph().stroke(style:StrokeStyle(lineWidth:1.2,lineCap:.round,lineJoin:.round)).frame(width:16,height:16)
                    } else {Image(systemName:glyph).font(.system(size:16,weight:.regular))}
                }.foregroundColor(highlight ? primary : white).frame(width:36,height:36)
                    .hypouNativeGlass(in:Circle(),tint:highlight ? primary.opacity(0.14) : .black.opacity(0.24),interactive:!disabled) {
                        surface(Circle(),black:0.30)
                    }
                if dot {Circle().fill(primary).frame(width:8,height:8).padding(4)}
            }.frame(width:44,height:44).contentShape(Rectangle())
        }.buttonStyle(.plain).disabled(disabled).opacity(disabled ? 0.6 : 1)
            .accessibilityLabel(title).accessibilityIdentifier(id)
    }
    @ViewBuilder private func compatibilityLine(_ value:ExploreVisualItem)->some View {
        if let label=value.matchLabel {
            HStack(spacing:6) {
                Image(systemName:"arrow.triangle.2.circlepath").accessibilityHidden(true)
                if let url=value.matchImage {
                    AsyncImage(url:url){ phase in
                        if let image=phase.image {image.resizable().scaledToFill()}
                        else {Image(systemName:"shippingbox")}
                    }.frame(width:18,height:18).clipShape(Circle()).accessibilityHidden(true)
                } else {Image(systemName:"shippingbox").accessibilityHidden(true)}
                Text(label).lineLimit(typeSize.isAccessibilitySize ? nil : 2)
            }.font(.caption.weight(.semibold)).foregroundColor(primary)
                .accessibilityElement(children:.combine).accessibilityIdentifier("explore.compatibility")
        }
    }
    private func compactInfo(_ value:ExploreVisualItem)->some View {
        Button(action:compactAction){
            VStack(alignment:.leading,spacing:0){
                if value.matchLabel != nil {compatibilityLine(value).padding(.bottom,6)}
                Text(value.title).font(HypouBrand.font(size:compactTitleSize,weight:.bold))
                    .tracking(-0.025*compactTitleSize).lineLimit(2).multilineTextAlignment(.leading)
                    .padding(.bottom,6)
                compactPriceLine(value.money).padding(.bottom,14)
                chips(value,location:true)
            }.frame(maxWidth:.infinity,alignment:.leading)
             .fixedSize(horizontal:false,vertical:true)
        }.buttonStyle(.plain).accessibilityLabel(["Ver detalhes do item: "+value.title,value.matchLabel].compactMap{$0}.joined(separator:". ")).accessibilityIdentifier("explore.open-detail")
    }
    @ViewBuilder private func compactPriceLine(_ money:String)->some View {
        if #available(iOS 16.0,*) {
            ViewThatFits(in:.horizontal) {
                HStack(spacing:12){compactPrice(money);detailsPill}.fixedSize(horizontal:true,vertical:false)
                VStack(alignment:.leading,spacing:4){compactPrice(money);detailsPill}
            }
        } else if typeSize.isAccessibilitySize {
            VStack(alignment:.leading,spacing:4){compactPrice(money);detailsPill}
        } else {
            HStack(spacing:12){compactPrice(money);detailsPill}
        }
    }
    private func compactPrice(_ money:String)->some View {
        Text(money).font(HypouBrand.font(size:compactPriceSize,weight:.semibold))
            .tracking(-0.025*compactPriceSize)
    }
    private var detailsPill:some View {
        HStack(spacing:4){Text("Detalhes");Image(systemName:"chevron.right").font(.system(size:12,weight:.medium))}
            .font(HypouBrand.font(size:compactCaptionSize,weight:.medium))
            .padding(.horizontal,10).frame(minHeight:28)
            .hypouNativeGlass(in:Capsule(),tint:.black.opacity(0.12),interactive:true) {
                surface(Capsule(),black:0.18,highlightStart:0.20,highlightEnd:0.08)
            }
            .fixedSize(horizontal:true,vertical:false)
    }
    private var actions:some View {
        HypouNativeGlassCluster(spacing:12) {
            HStack(spacing:28) {
                action("Flopou",id:"explore.flopou",color:flop,heart:false,perform:dislike)
                action("Hypou",id:"explore.hypou",color:primary,heart:true,perform:like)
            }
        }
    }
    private func action(_ title:String,id:String,color:Color,heart:Bool,perform:@escaping ()->Void)->some View {
        Button(action:perform) {
            ZStack {
                if heart { ExploreHeart().fill(color).frame(width:24,height:24) }
                else { ExploreCross().stroke(color,style:StrokeStyle(lineWidth:3.2,lineCap:.round)).frame(width:24,height:24) }
            }.frame(width:56,height:56)
                .hypouNativeGlass(in:Circle(),tint:color.opacity(0.14),interactive:true) {
                    surface(Circle(),black:0.20,highlightStart:0.07,highlightEnd:0)
                }
                .contentShape(Circle())
        }.buttonStyle(.plain).disabled(heart && !offerEnabled).accessibilityLabel(title).accessibilityIdentifier(id)
    }
    @ViewBuilder private func chips(_ value:ExploreVisualItem,location:Bool)->some View {
        if phase == .compact {
            if #available(iOS 16.0,*) {
                ViewThatFits(in:.horizontal) {
                    horizontalChips(value,location:location).fixedSize(horizontal:true,vertical:false)
                    nestedChips(value,location:location)
                }
            } else if typeSize.isAccessibilitySize {
                nestedChips(value,location:location)
            } else {horizontalChips(value,location:location)}
        } else if #available(iOS 16.0,*) {
            ViewThatFits(in:.horizontal){horizontalChips(value,location:location);nestedChips(value,location:location)}
        } else {horizontalChips(value,location:location)}
    }
    private func horizontalChips(_ value:ExploreVisualItem,location:Bool)->some View {
        HStack(spacing:6){
            chip(value.category);if !value.condition.isEmpty {chip(value.condition,icon:"shippingbox")}
            if location && !value.location.isEmpty {chip(value.location,icon:"mappin")}
        }
    }
    private func nestedChips(_ value:ExploreVisualItem,location:Bool)->some View {
        VStack(alignment:.leading,spacing:4) {
            horizontalChips(value,location:false)
            if location && !value.location.isEmpty {chip(value.location,icon:"mappin")}
        }
    }
    private func owner(_ name:String,action:@escaping ()->Void)->some View {
        Button(action:action){
            HStack(spacing:6) {
                Text(String(name.prefix(1)).uppercased()).font(HypouBrand.font(size:9,weight:.bold))
                    .frame(width:20,height:20).background(Circle().fill(.white.opacity(0.20)))
                Text(name.split(separator:" ").first.map(String.init) ?? name)
                    .font(HypouBrand.font(size:12,weight:.semibold)).lineLimit(1)
            }.padding(.leading,4).padding(.trailing,10).frame(height:28)
                .hypouNativeGlass(in:Capsule(),tint:.black.opacity(0.24),interactive:true) {
                    surface(Capsule(),black:0.30)
                }
                .frame(minHeight:44).contentShape(Rectangle())
        }.buttonStyle(.plain).accessibilityLabel("Ver perfil de "+name)
    }
    private func chip(_ value:String,icon:String?=nil)->some View {
        HStack(spacing:4) {
            if let icon {Image(systemName:icon).font(.system(size:10))}
            if phase == .expanded {
                Text(value).font(HypouBrand.font(size:compactCaptionSize,weight:.medium))
                    .lineLimit(1).fixedSize(horizontal:true,vertical:true)
            } else {
                Text(value).font(HypouBrand.font(size:compactCaptionSize,weight:.medium))
            }
        }.foregroundColor(white.opacity(0.94))
            .padding(.horizontal,8).padding(.vertical,2).background(Capsule().fill(stage.opacity(0.32)))
            .overlay(Capsule().strokeBorder(white.opacity(0.16),lineWidth:1))
    }
    @ViewBuilder private var detailCollapse:some View {
        let button=Button(action:compactAction) {
            Label("Recolher",systemImage:"chevron.down").font(HypouBrand.font(size:12,weight:.semibold))
                .foregroundColor(white.opacity(0.72)).padding(.horizontal,10).frame(minHeight:28)
                .hypouNativeGlass(in:Capsule(),tint:.black.opacity(0.18),interactive:true) {Color.clear}
                .frame(maxWidth:.infinity,minHeight:44).contentShape(Rectangle())
        }.buttonStyle(.plain).accessibilityIdentifier("explore.back.detail")
        if pages > 1 {
            // The legacy compact indicators stay hidden in details. Make their
            // existing directions available on a visible VoiceOver focus target.
            button.accessibilityValue("Foto \(page+1) de \(pages)")
                .accessibilityAction(named:Text("Foto anterior")) { previousPhoto() }
                .accessibilityAction(named:Text("Próxima foto")) { nextPhoto() }
        } else {button}
    }
    @ViewBuilder private func detailPriceAndChips(_ value:ExploreVisualItem)->some View {
        if typeSize.isAccessibilitySize {
            VStack(alignment:.leading,spacing:6) {
                Text(value.money).font(HypouBrand.font(size:detailPriceSize,weight:.extraBold))
                    .lineLimit(nil)
                    .fixedSize(horizontal:false,vertical:true)
                    .frame(maxWidth:.infinity,alignment:.leading)
                    .accessibilityLabel(value.money)
                separateDetailChips(value)
            }
        } else if #available(iOS 16.0,*) {
            ViewThatFits(in:.horizontal) {
                HStack(spacing:12) {
                    detailPrice(value.money)
                    detailChips(value)
                }.fixedSize(horizontal:true,vertical:true)
                stackedDetailPriceAndChips(value)
            }
        } else {
            stackedDetailPriceAndChips(value)
        }
    }
    private func detailPrice(_ money:String)->some View {
        Text(money).font(HypouBrand.font(size:detailPriceSize,weight:.extraBold))
            .lineLimit(1).fixedSize(horizontal:true,vertical:true)
    }
    private func detailChips(_ value:ExploreVisualItem)->some View {
        HStack(spacing:12) {
            chip(value.category)
            if !value.condition.isEmpty {chip(value.condition,icon:"shippingbox")}
        }
    }
    private func stackedDetailPriceAndChips(_ value:ExploreVisualItem)->some View {
        VStack(alignment:.leading,spacing:6) {
            detailUnbroken {detailPrice(value.money)}
            if #available(iOS 16.0,*) {
                ViewThatFits(in:.horizontal) {
                    detailChips(value).fixedSize(horizontal:true,vertical:true)
                    separateDetailChips(value)
                }
            } else {
                separateDetailChips(value)
            }
        }
    }
    private func separateDetailChips(_ value:ExploreVisualItem)->some View {
        VStack(alignment:.leading,spacing:6) {
            detailUnbroken {chip(value.category)}
            if !value.condition.isEmpty {detailUnbroken {chip(value.condition,icon:"shippingbox")}}
        }
    }
    @ViewBuilder private func detailUnbroken<Content:View>(@ViewBuilder _ content:()->Content)->some View {
        // A capsule wider than the viewport can scroll without shrinking or breaking its label.
        if #available(iOS 16.0,*) {
            ViewThatFits(in:.horizontal) {
                content().fixedSize(horizontal:true,vertical:true)
                ScrollView(.horizontal,showsIndicators:true) {content().fixedSize(horizontal:true,vertical:true)}
            }
        } else {
            ScrollView(.horizontal,showsIndicators:true) {content().fixedSize(horizontal:true,vertical:true)}
        }
    }
    private func expandedPanel(_ value:ExploreVisualItem,maxHeight:CGFloat)->some View {
        let bodyLimit=max(1,maxHeight-46)
        return VStack(spacing:2) {
            detailCollapse
            ScrollView(showsIndicators:false){
                VStack(alignment:.leading,spacing:16){
                    Text(value.title).font(HypouBrand.font(size:20,weight:.bold))
                        .accessibilityIdentifier("explore.detail.title")
                    compatibilityLine(value)
                    detailPriceAndChips(value)
                    Label(value.location.isEmpty ? "Local não informado" : value.location,systemImage:"mappin")
                        .font(HypouBrand.font(size:14,weight:.regular))
                    if !value.description.isEmpty {
                        VStack(alignment:.leading,spacing:6) {
                            Text("Descrição").font(HypouBrand.font(size:12,weight:.semibold)).foregroundColor(white.opacity(0.8))
                            Text(value.description).font(HypouBrand.font(size:14,weight:.regular)).textSelection(.enabled)
                        }
                    }
                    if let seller {
                        VStack(alignment:.leading,spacing:8) {
                            Text("Anunciante").font(HypouBrand.font(size:12,weight:.semibold))
                                .foregroundColor(white.opacity(0.8))
                            Button { seller(detailOffset) } label: {
                                HStack(spacing:12) {
                                    // J24's feed model has no verified avatar or profile name.
                                    // Preserve the navigation affordance without inventing a person.
                                    Circle().fill(white.opacity(0.15))
                                        .overlay {
                                            if let name=value.sellerName, !name.isEmpty {
                                                Text(String(name.prefix(1)).uppercased()).font(HypouBrand.font(size:16,weight:.bold))
                                            } else { Image(systemName:"person.fill").font(.system(size:18)) }
                                        }
                                        .overlay(Circle().strokeBorder(white.opacity(0.24),lineWidth:2))
                                        .frame(width:44,height:44).accessibilityHidden(true)
                                    Text(value.sellerName ?? "Ver perfil do anunciante")
                                        .font(HypouBrand.font(size:14,weight:.bold)).multilineTextAlignment(.leading)
                                    Spacer(minLength:0)
                                    Image(systemName:"chevron.right").font(.system(size:14,weight:.medium))
                                        .foregroundColor(white.opacity(0.8))
                                }.padding(12).frame(minHeight:44)
                                    .background(surface(RoundedRectangle(cornerRadius:12),black:0.64)).contentShape(Rectangle())
                            }.buttonStyle(.plain).accessibilityLabel("Ver perfil do anunciante")
                                .accessibilityIdentifier("explore.seller.open")
                        }
                    }
                    if showTrade {
                        Button(tradeTitle,action:like).font(HypouBrand.font(size:14,weight:.bold))
                            .foregroundColor(primary).disabled(!offerEnabled).accessibilityIdentifier("explore.offer")
                    }
                    if !actionError.isEmpty {
                        Text(actionError).font(HypouBrand.font(size:12,weight:.medium))
                            .accessibilityIdentifier("explore.action.error")
                    }
                }.foregroundColor(white.opacity(0.92)).frame(maxWidth:.infinity,alignment:.leading)
                    .padding(.horizontal,16).padding(.bottom,24)
                    .background(GeometryReader{g in Color.clear
                        .preference(key:ExploreArtOffset.self,value:g.frame(in:.named("hypou-explore-details")).minY)
                        .preference(key:ExploreArtBodyHeight.self,value:g.size.height)})
            }
            .frame(height:panelContentHeight > 0 ? min(panelContentHeight,bodyLimit) : bodyLimit)
            .coordinateSpace(name:"hypou-explore-details").onPreferenceChange(ExploreArtOffset.self){detailOffset=Int32(clamping:Int(max(0,-$0)))}
            .onPreferenceChange(ExploreArtBodyHeight.self){panelContentHeight=$0}
        }.fixedSize(horizontal:false,vertical:true)
            .background {
                ZStack {
                    if !reduceTransparency { RoundedRectangle(cornerRadius:16).fill(.ultraThinMaterial).environment(\.colorScheme,.dark) }
                    RoundedRectangle(cornerRadius:16).fill(panel)
                }
            }
            .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(white.opacity(0.16),lineWidth:1))
            .shadow(color:.black.opacity(0.42),radius:25,x:0,y:18)
    }
    private var message:some View {
        VStack(spacing:16) {
            if phase == .loading {
                ProgressView().tint(primary).accessibilityLabel("Carregando produtos")
            } else {
                if phase == .empty, let emptyImage {
                    emptyImage.resizable().scaledToFit().frame(width:224,height:218)
                        .accessibilityLabel("Baú vazio")
                }
                Text(phase == .error ? (footer.isEmpty ? "Não foi possível carregar os produtos." : footer) : phase == .missing ? "Este anúncio não está mais disponível." : "Ainda não há itens por aqui")
                    .font(HypouBrand.font(size:20,weight:.bold)).multilineTextAlignment(.center)
                if phase == .empty && !emptyHelp.isEmpty {
                    Text(emptyHelp).font(HypouBrand.font(size:14,weight:.regular)).foregroundColor(white.opacity(0.6))
                        .multilineTextAlignment(.center)
                }
                if phase != .missing && phase != .empty { captionButton("Tentar novamente",filled:true,perform:retry) }
                if !secondaryTitle.isEmpty { captionButton(secondaryTitle,filled:phase == .empty,perform:secondary) }
                if phase == .empty, let emptyClear {
                    captionButton("Limpar filtros",filled:false,perform:emptyClear)
                        .accessibilityIdentifier("explore.empty.clear")
                }
                if phase == .empty, let emptyAlternateTitle {
                    captionButton(emptyAlternateTitle,filled:false,perform:emptyAlternate)
                }
            }
        }.frame(maxWidth:320)
    }
    private func captionButton(_ name:String,filled:Bool,perform:@escaping ()->Void)->some View {
        Button(action:perform){
            Text(name).font(HypouBrand.font(size:14,weight:.bold)).foregroundColor(filled ? .black : white)
                .frame(maxWidth:.infinity,minHeight:48).background(Capsule().fill(filled ? primary : Color(white:0.15)))
                .overlay(Capsule().strokeBorder(white.opacity(filled ? 0 : 0.1 ),lineWidth:1))
        }.buttonStyle(.plain)
    }
    private func surface<S:InsettableShape>(_ shape:S,black:Double,
        highlightStart:Double=0.12,highlightEnd:Double=0.025)->some View {
        shape.fill(.black.opacity(reduceTransparency ? 0.92 : black))
            .background { if !reduceTransparency { shape.fill(.ultraThinMaterial).environment(\.colorScheme,.dark) } }
            .overlay(shape.fill(LinearGradient(colors:[white.opacity(reduceTransparency ? 0 : highlightStart),white.opacity(reduceTransparency ? 0 : highlightEnd)],startPoint:.topLeading,endPoint:.bottomTrailing)))
            .overlay(shape.strokeBorder(white.opacity(0.2),lineWidth:1))
    }
}

// BEGIN gallery track
private enum ExploreGalleryTrack {
    static func window(total:Int,active:Int,viewport:CGFloat)->Range<Int> {
        guard total>1,viewport.isFinite,viewport>0 else{return 0..<0}
        // Each resting dot occupies a 10pt slot, the 14pt current dot
        // adds 4pt, and the track has 8pt outer padding. Cap only on
        // narrow/dense cases so the gallery cannot overlap the toolbar.
        let budget=max(44,min(200,viewport-192))
        let count=min(total,max(1,Int((budget-12)/10)))
        let current=min(max(0,active),total-1)
        let start=min(max(0,current-count/2),total-count)
        return start..<(start+count)
    }
}
// END gallery track

// BEGIN compact geometry: parsed out verbatim for Swift Linux fixtures.
private struct ExploreCompactGeometry {
    let stage:CGSize
    let top:CGFloat
    let bottom:CGFloat
    let infoHeight:CGFloat

    // CSS: bottom+6rem, action space mt-3/h-14 and chip mb-1.5.
    static let infoBottom:CGFloat=96+56+12+6
    var safeTop:CGFloat {min(stage.height,max(0,top))}
    var mediaHeight:CGFloat {max(0,stage.height-safeTop-bottom-Self.infoBottom-infoHeight-8)}
    var maxPhotoWidth:CGFloat {max(0,stage.width-32)}
    var maxPhotoHeight:CGFloat {max(0,mediaHeight-24)}
    private var centerY:CGFloat {stage.height/2-safeTop}

    func frame(ratio:CGFloat)->CGRect {
        guard ratio.isFinite,ratio>0,maxPhotoWidth>0,maxPhotoHeight>0 else{return .zero}
        // CSS uses the available width. Tall images crop vertically;
        // wide images keep their intrinsic ratio.
        let height=min(maxPhotoHeight,maxPhotoWidth/ratio)
        guard height>0 else{return .zero}
        let y=max(12,min(mediaHeight-height-12,centerY-height/2))
        return CGRect(x:(stage.width-maxPhotoWidth)/2,y:safeTop+y,width:maxPhotoWidth,height:height)
    }
    func verticalAlignment(frame:CGRect)->CGFloat {
        let freeHeight=mediaHeight-frame.height
        guard freeHeight>0 else{return 0.5}
        return min(1,max(0,(centerY-frame.height/2)/freeHeight))
    }
}
// END compact geometry

private struct ExploreCompactInfoHeight:PreferenceKey {
    static var defaultValue:CGFloat {0}
    static func reduce(value:inout CGFloat,nextValue:()->CGFloat){value=max(value,nextValue())}
}
private struct ExplorePhotoFitSize:PreferenceKey {
    static var defaultValue:CGSize {.zero}
    static func reduce(value:inout CGSize,nextValue:()->CGSize){value=nextValue()}
}

/// Receives the same already-loaded Image. SwiftUI's initial fit provides
/// intrinsic ratio once per source; changing photos cannot reuse a stale ratio.
private struct ExploreCompactPhoto:View {
    let photo:Image
    let layout:ExploreCompactGeometry
    var scale:CGFloat=1
    @State private var ratio:CGFloat?

    var body:some View {
        ZStack(alignment:.topLeading) {
            if let ratio {
                let box=layout.frame(ratio:ratio)
                if box.width>0 && box.height>0 {
                    let renderedHeight=box.width/ratio
                    let y=renderedHeight/2+(box.height-renderedHeight)*layout.verticalAlignment(frame:box)
                    photo.resizable().frame(width:box.width,height:renderedHeight)
                        .position(x:box.width/2,y:y)
                        .frame(width:box.width,height:box.height)
                        .scaleEffect(scale,anchor:UnitPoint(x:0.5,y:layout.verticalAlignment(frame:box)))
                        .clipShape(RoundedRectangle(cornerRadius:16))
                        .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(.white.opacity(0.12),lineWidth:1))
                        .shadow(color:.black.opacity(0.40),radius:9,x:0,y:10)
                        .shadow(color:.black.opacity(0.70),radius:24,x:0,y:28)
                        .position(x:box.midX,y:box.midY)
                }
            } else if layout.maxPhotoWidth>0 && layout.maxPhotoHeight>0 {
                photo.resizable().scaledToFit()
                    .background(GeometryReader { fitted in
                        Color.clear.preference(key:ExplorePhotoFitSize.self,value:fitted.size)
                    })
                    .frame(width:layout.maxPhotoWidth,height:layout.maxPhotoHeight)
                    .position(x:layout.stage.width/2,y:layout.safeTop+12+layout.maxPhotoHeight/2)
            }
        }
        .frame(width:layout.stage.width,height:layout.stage.height)
        .onPreferenceChange(ExplorePhotoFitSize.self) { size in
            guard ratio==nil,size.width>0,size.height>0 else{return}
            let current=size.width/size.height
            if current.isFinite && current>0 {ratio=current}
        }.allowsHitTesting(false)
    }
}

/// Expanded web media uses object-fit: contain, with the stored focal point
/// as both the position in the letterbox and the zoom anchor.
private struct ExploreExpandedPhoto:View {
    let photo:Image
    let size:CGSize
    let x:CGFloat
    let y:CGFloat
    let scale:CGFloat
    @State private var ratio:CGFloat?
    var body:some View {
        ZStack(alignment:.topLeading) {
            if let ratio, size.width>0,size.height>0 {
                let width=min(size.width,size.height*ratio)
                let height=width/ratio
                photo.resizable().frame(width:width,height:height)
                    .position(x:width/2+(size.width-width)*x,y:height/2+(size.height-height)*y)
                    .frame(width:size.width,height:size.height)
                    .scaleEffect(scale,anchor:UnitPoint(x:x,y:y))
                    .clipped()
            } else {
                photo.resizable().scaledToFit()
                    .background(GeometryReader { fitted in
                        Color.clear.preference(key:ExplorePhotoFitSize.self,value:fitted.size)
                    })
                    .frame(width:size.width,height:size.height)
            }
        }
        .frame(width:size.width,height:size.height)
        .onPreferenceChange(ExplorePhotoFitSize.self) { measured in
            if ratio==nil,measured.width>0,measured.height>0 {
                let value=measured.width/measured.height
                if value.isFinite,value>0 {ratio=value}
            }
        }.allowsHitTesting(false)
    }
}

private struct ExplorePhotoAmbient:View {
    let photo:Image
    let size:CGSize
    var body:some View {
        ZStack {
            // contrast(0.70) followed by brightness(0.80) gives 0.56*c+0.12.
            // Approximate with source opacity and a neutral floor, not additive brightness(-0.20).
            Color(white:0.12/0.44)
            photo.resizable().scaledToFill().frame(width:size.width,height:size.height)
                .scaleEffect(1.08).blur(radius:24).saturation(0.85).opacity(0.56)
            LinearGradient(stops:[
                .init(color:.black.opacity(0.12),location:0),
                .init(color:.clear,location:0.35),
                .init(color:.black.opacity(0.12),location:1)
            ],startPoint:.top,endPoint:.bottom)
        }.frame(width:size.width,height:size.height).clipped()
         .allowsHitTesting(false).accessibilityHidden(true)
    }
}

private struct ExploreArtOffset:PreferenceKey {
    static let defaultValue:CGFloat=0
    static func reduce(value:inout CGFloat,nextValue:()->CGFloat){value=nextValue()}
}
private struct ExploreArtBodyHeight:PreferenceKey {
    static let defaultValue:CGFloat=0
    static func reduce(value:inout CGFloat,nextValue:()->CGFloat){value=nextValue()}
}
private struct ExploreCross:Shape {
    func path(in rect:CGRect)->Path {
        Path{p in
            p.move(to:CGPoint(x:rect.width*0.25,y:rect.height*0.25));p.addLine(to:CGPoint(x:rect.width*0.75,y:rect.height*0.75))
            p.move(to:CGPoint(x:rect.width*0.75,y:rect.height*0.25));p.addLine(to:CGPoint(x:rect.width*0.25,y:rect.height*0.75))
        }
    }
}
private struct ExploreHeart:Shape {
    func path(in r:CGRect)->Path {
        func p(_ x:CGFloat,_ y:CGFloat)->CGPoint {CGPoint(x:r.width*x,y:r.height*y)}
        return Path{a in
            a.move(to:p(0.5,0.87))
            a.addCurve(to:p(0.12,0.47),control1:p(0.40,0.78),control2:p(0.23,0.60))
            a.addCurve(to:p(0.50,0.27),control1:p(-0.05,0.15),control2:p(0.32,-0.01))
            a.addCurve(to:p(0.88,0.47),control1:p(0.68,-0.01),control2:p(1.05,0.15))
            a.addCurve(to:p(0.5,0.87),control1:p(0.77,0.60),control2:p(0.60,0.78));a.closeSubpath()
        }
    }
}
private struct ExploreShareGlyph:Shape {
    func path(in r:CGRect)->Path {
        func pt(_ x:CGFloat,_ y:CGFloat)->CGPoint{CGPoint(x:r.width*x,y:r.height*y)}
        return Path{p in
            p.move(to:pt(0.30,0.46));p.addLine(to:pt(0.66,0.26))
            p.move(to:pt(0.30,0.54));p.addLine(to:pt(0.66,0.74))
            for n in [pt(0.18,0.50),pt(0.78,0.18),pt(0.78,0.82)]{p.addEllipse(in:CGRect(x:n.x-1.9,y:n.y-1.9,width:3.8,height:3.8))}
        }
    }
}

private struct ExploreBrandFilters:View {
    let controller:ExploreController
    let criteria:ExploreCriteria
    let openSaved:(()->Void)?
    @Environment(\.dismiss) private var dismiss
    @State private var selected:Set<String>
    @State private var lower:String
    @State private var upper:String
    @State private var search:String
    @State private var condition:String
    @State private var order:String
    @State private var invalid=false
    private let color=Color(red:15/255.0,green:230/255.0,blue:223/255.0)
    private let card=Color(white:0.15)
    private let all=ExploreRules.shared.categories
    private let emoji=["📱","🚗","👕","🛋️","🏠","🎮","💻","⚽","📚","🎸","🔧","📦"]
    init(controller:ExploreController,criteria:ExploreCriteria,openSaved:(()->Void)?){
        self.controller=controller;self.criteria=criteria;self.openSaved=openSaved
        _selected=State(initialValue:criteria.categories)
        _lower=State(initialValue:criteria.min==0 ? "" : ExploreRules.shared.formatCents(cents:criteria.min).replacingOccurrences(of:"R$ ",with:""))
        _upper=State(initialValue:criteria.max<0 ? "" : ExploreRules.shared.formatCents(cents:criteria.max).replacingOccurrences(of:"R$ ",with:""))
        _search=State(initialValue:criteria.term);_condition=State(initialValue:criteria.condition);_order=State(initialValue:criteria.order)
    }
    var body:some View {
        ScrollView {
            VStack(alignment:.leading,spacing:20) {
                HStack {
                    Text("Configurar busca").font(HypouBrand.font(size:18,weight:.bold)).accessibilityAddTraits(.isHeader)
                    Spacer()
                    Button("Fechar"){dismiss()}.foregroundColor(.white.opacity(0.7)).frame(minHeight:44)
                }
                VStack(alignment:.leading,spacing:12){
                    HStack{
                        Text("Interesses").font(HypouBrand.font(size:14,weight:.bold))
                        Spacer()
                        Button("Todos"){selected = selected.count == all.count ? [] : Set(all)}
                            .font(HypouBrand.font(size:12,weight:.bold)).padding(.horizontal,10).padding(.vertical,4)
                            .background(Capsule().fill(selected.count==all.count ? color : .clear))
                            .foregroundColor(selected.count==all.count ? .black : .white.opacity(0.6))
                    }
                    if #available(iOS 16.0,*) {
                        ExploreFilterWrap(spacing:8) {categoryButtons}
                    } else {
                        LazyVGrid(columns:[GridItem(.adaptive(minimum:103),spacing:8)],alignment:.leading,spacing:8){categoryButtons}
                    }
                }
                VStack(alignment:.leading,spacing:8){
                    Text("Faixa de preço").font(HypouBrand.font(size:14,weight:.bold))
                    HStack(spacing:12) {
                        price("Mínimo",placeholder:"0,00",value:$lower)
                        price("Máximo",placeholder:"Sem limite",value:$upper)
                    }
                    if invalid {Text("Confira a faixa de valores.").font(.caption).foregroundColor(.red)}
                }
                HStack(spacing:12) {
                    filterButton("Limpar",filled:false){selected=[];lower="";upper="";invalid=false;search="";condition="";order="recent"}
                    filterButton("Aplicar",filled:true){
                        if controller.filters(term:search,categories:Array(selected),minimum:lower,maximum:upper,condition:condition,order:order){dismiss()}
                        else{invalid=true}
                    }
                }
                DisclosureGroup("Mais opções"){
                    TextField("Buscar anúncios",text:$search).textFieldStyle(.roundedBorder).padding(.top,8)
                    Picker("Condição",selection:$condition) {
                        Text("Todas").tag("");Text("Novo").tag("new");Text("Semi-novo").tag("like_new");Text("Usado").tag("used");Text("Bem usado").tag("worn")
                    }
                    Picker("Ordem",selection:$order) {
                        Text("Recentes").tag("recent");Text("Menor valor").tag("price_asc");Text("Maior valor").tag("price_desc")
                    }
                }.font(HypouBrand.font(size:12,weight:.medium)).foregroundColor(.white.opacity(0.75))
                if let openSaved { Button("Itens salvos",action:openSaved).font(HypouBrand.font(size:12,weight:.semibold)).foregroundColor(color) }
            }.padding(24)
        }.background(Color(white:0.11).ignoresSafeArea()).foregroundColor(.white).environment(\.colorScheme,.dark)
    }
    private var categoryButtons:some View {
        ForEach(Array(all.enumerated()),id:\.offset){index,value in
            Button {
                if selected.contains(value){selected.remove(value)}else{selected.insert(value)}
            } label:{
                Text((index<emoji.count ? emoji[index]+" " : "")+value)
                    .font(HypouBrand.font(size:12,weight:.bold)).multilineTextAlignment(.center)
                    .foregroundColor(selected.contains(value) ? .black : .white.opacity(0.65))
                    .padding(.horizontal,12).frame(minHeight:44)
                    .background(Capsule().fill(selected.contains(value) ? color : card))
                    .overlay(Capsule().strokeBorder(selected.contains(value) ? color : .white.opacity(0.1),lineWidth:1))
            }.buttonStyle(.plain).accessibilityAddTraits(selected.contains(value) ? .isSelected : [])
        }
    }
    private func price(_ name:String,placeholder:String,value:Binding<String>)->some View{
        VStack(alignment:.leading,spacing:6){
            Text(name).font(HypouBrand.font(size:12,weight:.semibold)).foregroundColor(.white.opacity(0.60))
            HStack(spacing:8) {
                Text("R$").font(HypouBrand.font(size:14,weight:.regular)).foregroundColor(.white.opacity(0.60))
                TextField(placeholder,text:Binding(get:{value.wrappedValue},set:{edited in
                    value.wrappedValue=edited
                    invalid=false
                })).keyboardType(.decimalPad).font(HypouBrand.font(size:16,weight:.regular))
                    .accessibilityLabel(Text(name))
            }.padding(.horizontal,12).frame(minHeight:48)
                .background(RoundedRectangle(cornerRadius:12).fill(card))
                .overlay(RoundedRectangle(cornerRadius:12).strokeBorder(.white.opacity(0.1),lineWidth:1))
        }
    }
    private func filterButton(_ label:String,filled:Bool,action:@escaping ()->Void)->some View{
        Button(action:action){
            Text(label).font(HypouBrand.font(size:14,weight:.bold)).foregroundColor(filled ? .black : .white)
                .frame(maxWidth:.infinity,minHeight:48).background(RoundedRectangle(cornerRadius:16).fill(filled ? color : card))
                .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(.white.opacity(filled ? 0 : 0.1),lineWidth:1))
        }.buttonStyle(.plain)
    }
}

// PRODUCTION: flex-wrap gap-2 in Explorar.tsx. Native Layout preserves
// intrinsic button widths rather than equal columns; older iOS uses its grid.
@available(iOS 16.0, *)
private struct ExploreFilterWrap: Layout {
    let spacing:CGFloat
    private struct Item {
        let origin:CGPoint
        let size:CGSize
    }
    private func arrange(_ subviews:Subviews,width:CGFloat)->([Item],CGSize) {
        var items:[Item]=[]
        var x:CGFloat=0,y:CGFloat=0,rowHeight:CGFloat=0,usedWidth:CGFloat=0
        let available=max(1,width)
        for subview in subviews {
            let ideal=subview.sizeThatFits(.unspecified)
            let size=subview.sizeThatFits(ProposedViewSize(width:min(available,ideal.width),height:nil))
            if x>0 && x+size.width>available {
                x=0;y+=rowHeight+spacing;rowHeight=0
            }
            items.append(Item(origin:CGPoint(x:x,y:y),size:size))
            usedWidth=max(usedWidth,x+size.width)
            rowHeight=max(rowHeight,size.height)
            x+=size.width+spacing
        }
        return (items,CGSize(width:usedWidth,height:y+rowHeight))
    }
    func sizeThatFits(proposal:ProposedViewSize,subviews:Subviews,cache:inout ()) -> CGSize {
        let intrinsicWidth=subviews.reduce(CGFloat(0)){$0+$1.sizeThatFits(.unspecified).width+spacing}
        let width=proposal.width.flatMap{$0.isFinite ? $0:nil} ?? intrinsicWidth
        return arrange(subviews,width:width).1
    }
    func placeSubviews(in bounds:CGRect,proposal:ProposedViewSize,subviews:Subviews,cache:inout ()) {
        let items=arrange(subviews,width:bounds.width).0
        for (index,item) in items.enumerated() {
            subviews[index].place(at:CGPoint(x:bounds.minX+item.origin.x,y:bounds.minY+item.origin.y),
                                  anchor:.topLeading,proposal:ProposedViewSize(width:item.size.width,height:item.size.height))
        }
    }
}
