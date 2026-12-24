import SwiftUI

private struct ChromeHidePreference:PreferenceKey {
    static var defaultValue:Bool {false}
    static func reduce(value:inout Bool,nextValue:()->Bool){value=value||nextValue()}
}
private struct ChromeByTab:PreferenceKey {
    static var defaultValue:[Int:Bool] {[:]}
    static func reduce(value:inout [Int:Bool],nextValue:()->[Int:Bool]){
        value.merge(nextValue(),uniquingKeysWith:{ $0 || $1 })
    }
}
extension View {
    /// Mark the native equivalent of /conversa/:id, /item/:id or an actually blocking overlay.
    /// Inline Explorar card expansion is not itself a route that hides the nav.
    func hypouHidesChrome(_ value:Bool)->some View {preference(key:ChromeHidePreference.self,value:value)}
}
private struct ChromeTrackTab<Content:View>:View {
    let index:Int
    let content:Content
    @State private var hidden=false
    var body:some View {
        content.onPreferenceChange(ChromeHidePreference.self){hidden=$0}
            .safeAreaInset(edge:.bottom,spacing:0) {
                if index != BrandTab.explore.rawValue && !hidden {
                    Color.clear.frame(height:64).allowsHitTesting(false).accessibilityHidden(true)
                }
            }
            .preference(key:ChromeByTab.self,value:[index:hidden])
    }
}

private enum BrandTab:Int,CaseIterable,Identifiable {
    case explore, trades, chat, account
    var id:Int{rawValue}
    var title:String {
        switch self {case .explore:return "Explorar";case .trades:return "Trocas"
        case .chat:return "Chat";case .account:return "Perfil"}
    }
    var asset:String {
        switch self {case .explore:return "NavCompass";case .trades:return "NavHandshake"
        case .chat:return "NavMessageSquare";case .account:return "NavCircleUser"}
    }
    var symbol:String {
        switch self {case .explore:return "safari";case .trades:return "arrow.left.arrow.right"
        case .chat:return "bubble.left.and.bubble.right";case .account:return "person.crop.circle"}
    }
}

/// Appearance only. TabView keeps existing child identities/lifecycle and the selection binding.
/// iOS15 fallback uses the native TabView; compare the custom bar only on iOS16+.
/// Does not load badges, accounts, listings or RPCs.
struct HypouTabShell<E:View,M:View,C:View,A:View>:View {
    @Binding var selection:Int
    let explore:E
    let market:M
    let chat:C
    let account:A
    var badges:[Int:Int]=[:]
    var badgeErrors:Set<Int>=[]
    var retryBadge:((Int)->Void)?
    @State private var hidden:[Int:Bool]=[:]
    init(selection:Binding<Int>,badges:[Int:Int]=[:],badgeErrors:Set<Int>=[],retryBadge:((Int)->Void)?=nil,
         @ViewBuilder explore:()->E,@ViewBuilder market:()->M,
         @ViewBuilder chat:()->C,@ViewBuilder account:()->A) {
        _selection=selection;self.explore=explore();self.market=market();self.chat=chat();self.account=account()
        self.badges=badges;self.badgeErrors=badgeErrors;self.retryBadge=retryBadge
    }
    var body:some View {
        Group {
            if #available(iOS 16.0,*) {customShell}
            else {nativeFallback}
        }
        .preferredColorScheme(.dark)
        .background(HypouBrandBackdrop())
    }
    @available(iOS 16.0,*)
    private var customShell:some View {
        TabView(selection:$selection) {
            page(.explore,explore);page(.trades,market);page(.chat,chat);page(.account,account)
        }
        .onPreferenceChange(ChromeByTab.self){hidden=$0}
        .overlay(alignment:.bottom){
            if hidden[selection] != true {
                HypouBrandTabCapsule(selection:$selection,badges:badges).padding(.horizontal,16).offset(y:8)
            }
        }
    }
    @available(iOS 16.0,*)
    private func page<V:View>(_ id:BrandTab,_ view:V)->some View {
        ChromeTrackTab(index:id.rawValue,content:retrySurface(id,content:view))
            .toolbar(.hidden,for:.tabBar)
            .tabItem {Label(id.title,systemImage:id.symbol)}.tag(id.rawValue)
    }
    private var nativeFallback:some View {
        TabView(selection:$selection){
            explore.tabItem{Label(BrandTab.explore.title,systemImage:BrandTab.explore.symbol)}.tag(0)
            retrySurface(.trades,content:market).tabItem{Label(BrandTab.trades.title,systemImage:BrandTab.trades.symbol)}.badge(nativeBadge(.trades)).tag(1)
            retrySurface(.chat,content:chat).tabItem{Label(BrandTab.chat.title,systemImage:BrandTab.chat.symbol)}.badge(nativeBadge(.chat)).tag(2)
            account.tabItem{Label(BrandTab.account.title,systemImage:BrandTab.account.symbol)}.tag(3)
        }.tint(HypouBrand.primary)
    }
    private func nativeBadge(_ tab:BrandTab)->Text? {
        guard let count=badges[tab.rawValue],count>0 else{return nil}
        return Text(count>99 ? "99+":String(count))
    }
    @ViewBuilder private func retrySurface<V:View>(_ tab:BrandTab,content:V)->some View {
        if tab == .trades || tab == .chat {
            BadgeRetrySurface(content:content,show:selection==tab.rawValue && badgeErrors.contains(tab.rawValue) && retryBadge != nil,
                              label:tab.title,action:{retryBadge?(tab.rawValue)})
        } else {content}
    }
}
private struct BadgeRetrySurface<Content:View>:View {
    let content:Content
    let show:Bool
    let label:String
    let action:()->Void
    @State private var hidden=false
    var body:some View {
        content.onPreferenceChange(ChromeHidePreference.self){hidden=$0}
            .safeAreaInset(edge:.top,spacing:0) {
                if show && !hidden {
                    Button(action:action) {
                        Label("Contagem indisponível. Tentar novamente",systemImage:"arrow.clockwise")
                            .font(.footnote).frame(maxWidth:.infinity,minHeight:44)
                    }.buttonStyle(.plain)
                     .foregroundColor(HypouBrand.primary).background(HypouBrand.background)
                     .accessibilityLabel("Atualizar contagem de "+label)
                     .accessibilityIdentifier("hypou.badge.retry."+label)
                }
            }
    }
}
struct HypouBrandTabCapsule:View {
    @Binding var selection:Int
    var badges:[Int:Int]=[:]
    @Environment(\.accessibilityReduceMotion) private var reducedMotion
    @Namespace private var motion
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    var body:some View {
        HStack(spacing:6){
            ForEach(BrandTab.allCases) { tab in
                Button {
                    if tab.rawValue != selection {
                        if reducedMotion { selection=tab.rawValue }
                        else {withAnimation(.spring(response:0.29,dampingFraction:0.75)){selection=tab.rawValue}}
                    }
                } label: {
                    VStack(spacing:4){
                        Image(tab.asset).renderingMode(.template).resizable().frame(width:18,height:18).accessibilityHidden(true)
                        Text(tab.title)
                            .font(HypouBrand.font(size:12,weight:.semibold)).lineLimit(1).minimumScaleFactor(0.75)
                    }.foregroundStyle(tab.rawValue == selection ? HypouBrand.primary : HypouBrand.text.opacity(0.75))
                    .frame(maxWidth:.infinity).frame(minHeight:48)
                    .background {
                        if tab.rawValue==selection {
                            selectedMaterial
                                .matchedGeometryEffect(id:"hypou-active-pill",in:motion)
                        }
                    }.overlay(alignment:.topTrailing){
                        if let count=badges[tab.rawValue],(tab == .trades || tab == .chat),count>0 {
                            Text(count>99 ? "99+":String(count))
                                .font(HypouBrand.font(size:10,weight:.bold)).foregroundStyle(.white)
                                .frame(minWidth:18,minHeight:18)
                                .padding(.horizontal,count>9 ? 2:0)
                                .background(HypouBrand.pink,in:Capsule())
                                .overlay(Capsule().strokeBorder(HypouBrand.background,lineWidth:2))
                                .padding(2).accessibilityHidden(true)
                        }
                    }.contentShape(Rectangle())
                }.buttonStyle(.plain).accessibilityLabel(tab.title)
                  .accessibilityIdentifier("hypou.tab."+String(tab.rawValue))
                 .accessibilityValue(badgeLabel(tab))
                 .accessibilityAddTraits(tab.rawValue == selection ? .isSelected : [])
            }
        }
        // c17f1a2 uses CSS 8/6pt plus the visible one-point rim.
        .padding(.horizontal,9).padding(.vertical,7).frame(maxWidth:352)
        // One native glass shape for the four-control capsule. The selected
        // indicator remains a paint, not a second overlapping glass surface.
        .hypouNativeGlass(in:Capsule(),tint:HypouBrand.background.opacity(0.18),interactive:false) {
            navMaterial
        }
        .overlay {
            if !HypouNativeGlassPlatform.enabled(reduceTransparency:reduceTransparency) {
                Capsule().strokeBorder(Color.white.opacity(0.20),lineWidth:1).allowsHitTesting(false)
            }
        }
        .accessibilityElement(children:.contain).accessibilityIdentifier("hypou.bottomNavigation")
    }
    private var navMaterial:some View {
        let shape=Capsule()
        return ZStack {
            if reduceTransparency {
                shape.fill(HypouBrand.background)
            } else {
                // SwiftUI material supplies system backdrop blur. This is not a fixed
                // radius approximation or the standalone renderer's alpha-only fallback.
                shape.fill(.ultraThinMaterial).opacity(0.64)
                shape.fill(Color.black.opacity(0.38))
            }
            shape.fill(LinearGradient(colors:[Color.white.opacity(0.16),Color.white.opacity(0.045)],
                                      startPoint:.topLeading,endPoint:.bottomTrailing))
        }.shadow(color:.black.opacity(0.20),radius:9,y:4).allowsHitTesting(false)
    }
    private var selectedMaterial:some View {
        let shape=Capsule()
        return ZStack {
            shape.fill(HypouBrand.primary.opacity(reduceTransparency ? 0.16 : 0.10))
            shape.fill(LinearGradient(colors:[Color.white.opacity(0.15),HypouBrand.primary.opacity(0.08)],
                                      startPoint:.topLeading,endPoint:.bottomTrailing))
            shape.strokeBorder(HypouBrand.primary.opacity(0.40),lineWidth:1)
            shape.strokeBorder(LinearGradient(colors:[Color.white.opacity(0.20),Color.clear],
                                              startPoint:.top,endPoint:.bottom),lineWidth:0.5).padding(1)
        }.allowsHitTesting(false)
    }
    private func badgeLabel(_ tab:BrandTab)->String {
        guard let n=badges[tab.rawValue],n>0 else {return ""}
        return tab == .trades ? "\(n) "+(n==1 ? "troca pendente":"trocas pendentes")
            : tab == .chat ? "\(n) "+(n==1 ? "nova mensagem":"novas mensagens") : ""
    }
}

// Native optical layer for app-target controls. Never projected onto content.
private enum HypouNativeGlassPlatform {
    static func enabled(reduceTransparency:Bool)->Bool {
        #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
        if #available(iOS 26.0,*) {return !reduceTransparency}
        #endif
        return false
    }
}

@MainActor struct HypouNativeGlassCluster<Controls:View>:View {
    let spacing:CGFloat
    private let controls:Controls
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    init(spacing:CGFloat,@ViewBuilder content:()->Controls) {
        self.spacing=spacing;self.controls=content()
    }
    @ViewBuilder var body:some View {
        #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
        if #available(iOS 26.0,*),HypouNativeGlassPlatform.enabled(reduceTransparency:reduceTransparency) {
            GlassEffectContainer(spacing:spacing){controls}
        } else {controls}
        #else
        controls
        #endif
    }
}

@MainActor private struct HypouNativeGlassSurface<S:Shape,Fallback:View>:ViewModifier {
    let shape:S
    let tint:Color?
    let interactive:Bool
    let fallback:Fallback
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @ViewBuilder func body(content:Content)->some View {
        #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
        if #available(iOS 26.0,*),HypouNativeGlassPlatform.enabled(reduceTransparency:reduceTransparency) {
            if interactive {content.glassEffect(.regular.tint(tint).interactive(),in:shape)}
            else {content.glassEffect(.regular.tint(tint),in:shape)}
        } else {content.background {fallback}}
        #else
        content.background {fallback}
        #endif
    }
}

extension View {
    /// Apply only to the functional layer, after sizing; fallback is the old background.
    @MainActor func hypouNativeGlass<S:Shape,Fallback:View>(in shape:S,tint:Color?=nil,
            interactive:Bool=false,@ViewBuilder fallback:()->Fallback)->some View {
        modifier(HypouNativeGlassSurface(shape:shape,tint:tint,interactive:interactive,fallback:fallback()))
    }
}
