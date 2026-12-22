#if os(iOS)
import SwiftUI
import Foundation

/// Presentation labels for the real /partidas route; no trade mutation or business rules here.
public enum MarketProposalFilter: String, CaseIterable, Identifiable, Hashable {
    case all, received, sent, cancelled, completed
    public var id:String { rawValue }
    public var label:String {
        switch self {
        case .all:return "Todos"
        case .received:return "Recebidas"
        case .sent:return "Enviadas"
        case .cancelled:return "Canceladas"
        case .completed:return "Concluídas"
        }
    }
    var emptyTitle:String {
        switch self {
        case .all,.received:return "Nenhuma proposta por enquanto"
        case .sent:return "Nenhuma proposta enviada"
        case .cancelled:return "Nenhuma proposta cancelada"
        case .completed:return "Nenhuma negociação concluída"
        }
    }
    var emptyDetail:String {
        switch self {
        case .all,.received:return "Curta itens e monte uma oferta para iniciar sua primeira negociação."
        case .sent:return "Explore itens e monte uma oferta para enviar sua primeira proposta."
        case .cancelled:return "Propostas canceladas ou recusadas aparecem aqui."
        case .completed:return "Suas negociações concluídas aparecem aqui."
        }
    }
}
public enum MarketProposalBadgeTone {
    case recent, pending, negotiating, sent, completed, cancelled
}

/// An authenticated projection must be sourced from scoped repository output. A missing field is
/// not filled by fixture data. Images are preloaded by the owning session; this view performs no fetch.
public struct MarketProposalVisualRow: Identifiable {
    public let id:UUID
    public let filter:MarketProposalFilter
    public let person:String?
    public let item:String
    public let value:String?
    public let offer:String?
    public let sentByMe:Bool
    public let badge:String?
    public let tone:MarketProposalBadgeTone
    public let avatar:Image?
    public let thumbnail:Image?
    public let needsConfirmation:Bool
    public let hasChat:Bool
    public init(id:UUID,filter:MarketProposalFilter,person:String?,item:String,value:String?,offer:String?,sentByMe:Bool,
                badge:String?,tone:MarketProposalBadgeTone,avatar:Image?=nil,thumbnail:Image?=nil,
                needsConfirmation:Bool=false,hasChat:Bool=false) {
        self.id=id;self.filter=filter;self.person=person;self.item=item;self.value=value;self.offer=offer
        self.sentByMe=sentByMe;self.badge=badge;self.tone=tone;self.avatar=avatar;self.thumbnail=thumbnail
        self.needsConfirmation=needsConfirmation;self.hasChat=hasChat
    }
}

public struct MarketProposalPalette {
    public let background:Color, card:Color, muted:Color, foreground:Color, subtle:Color, primary:Color, selectedText:Color
    public let amber:Color, success:Color, cancelled:Color
    public let font:(CGFloat,Font.Weight)->Font
    public init(background:Color,card:Color,muted:Color,foreground:Color,subtle:Color,primary:Color,selectedText:Color,
                amber:Color,success:Color,cancelled:Color,font:@escaping(CGFloat,Font.Weight)->Font) {
        self.background=background;self.card=card;self.muted=muted;self.foreground=foreground;self.subtle=subtle
        self.primary=primary;self.selectedText=selectedText;self.amber=amber;self.success=success;self.cancelled=cancelled;self.font=font
    }
    func tint(_ tone:MarketProposalBadgeTone)->Color {
        switch tone {
        case .sent:return amber
        case .completed:return success
        case .cancelled:return cancelled
        case .recent,.negotiating,.pending:return primary
        }
    }
}
public enum MarketProposalListState {
    case loading, failed
    /// Counts are authoritative aggregate values, not the size of a partial page.
    /// A loading/failed next page must never be presented as an empty account.
    case loaded(rows:[MarketProposalVisualRow], counts:[MarketProposalFilter:Int], hasMore:Bool)
}

/// Place in the host's Trocas slot. Never mounts editor/wishlist in this tab (those are separate
/// routes in React). All writes and current owner/target verification remain in existing KMP paths.
public struct MarketProposalListView: View {
    private let state:MarketProposalListState
    private let palette:MarketProposalPalette
    @Binding private var selection:MarketProposalFilter
    @ScaledMetric(relativeTo:.subheadline) private var scaledFilterHeight:CGFloat=44
    private var filterHeight:CGFloat { max(44,scaledFilterHeight) }
    #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @Environment(\.colorSchemeContrast) private var schemeContrast
    #endif
    private let open:(UUID)->Void
    private let explore:()->Void
    private let retry:()->Void
    private let more:(()->Void)?
    private let onChat:((UUID)->Void)?
    public init(state:MarketProposalListState,palette:MarketProposalPalette,selection:Binding<MarketProposalFilter>,
                onOpen:@escaping(UUID)->Void,onExplore:@escaping()->Void,onRetry:@escaping()->Void,
                onLoadMore:(()->Void)?=nil,onChat:((UUID)->Void)?=nil) {
        self.state=state;self.palette=palette;self._selection=selection;self.open=onOpen
        self.explore=onExplore;self.retry=onRetry;self.more=onLoadMore;self.onChat=onChat
    }
    public var body:some View {
        VStack(alignment:.leading,spacing:0) {
            Text("Propostas").font(palette.font(28,.bold)).tracking(-0.7)
                .foregroundColor(palette.foreground).accessibilityAddTraits(.isHeader)
                .accessibilityIdentifier("market.proposals.title")
                .padding(.horizontal,20).padding(.vertical,16)
            filters
            ScrollView(.vertical,showsIndicators:false) {
                LazyVStack(alignment:.leading,spacing:12) { bodyContent }
                    .padding(.horizontal,20).padding(.bottom,112)
                    .frame(maxWidth:.infinity,alignment:.leading)
            }.accessibilityIdentifier("market.proposals.scroll")
        }.frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.topLeading)
            .background(palette.background)
    }
    private var filters:some View {
        ScrollView(.horizontal,showsIndicators:false) {
            filterControlRail
        // The horizontal viewport must not consume the vertical list's proposal.
        // Keep the CSS touch minimum and grow when the system text size asks for it.
        }.frame(height:filterHeight).mask {
            GeometryReader { geometry in
                let width=max(geometry.size.width,32)
                LinearGradient(stops:[.init(color:.black,location:0),.init(color:.black,location:1-32/width),
                                      .init(color:.clear,location:1)],startPoint:.leading,endPoint:.trailing)
            }
        }.padding(.bottom,16)
            .accessibilityElement(children:.contain).accessibilityLabel("Filtros de propostas")
    }
    @ViewBuilder private var filterControlRail:some View {
        // One native grouping for the fixed navigation controls, never for proposal-card content.
        #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
        if #available(iOS 26.0,*), !reduceTransparency, schemeContrast == .standard {
            GlassEffectContainer(spacing:6) { filterButtons }
        } else { filterButtons }
        #else
        filterButtons
        #endif
    }
    private var filterButtons:some View {
        HStack(spacing:8) {
            ForEach(MarketProposalFilter.allCases) { option in
                let selected=selection==option
                Button { selection=option } label: {
                    filterFace(option,selected:selected).contentShape(Rectangle())
                }.buttonStyle(.plain).accessibilityAddTraits(selected ? [.isSelected] : [])
                    .accessibilityIdentifier("market.proposals.filter."+option.rawValue)
            }
        }.padding(.horizontal,20)
    }
    private func filterText(_ option:MarketProposalFilter,color:Color)->some View {
        Text(filterLabel(option)).font(palette.font(13,.semibold)).lineLimit(1).fixedSize(horizontal:true,vertical:false)
            .foregroundColor(color).padding(.horizontal,14).frame(minHeight:filterHeight)
    }
    private func opaqueFilter(_ option:MarketProposalFilter,selected:Bool)->some View {
        filterText(option,color:selected ? palette.selectedText : palette.foreground.opacity(0.7))
            .background(Capsule().fill(selected ? palette.primary : palette.card))
            .overlay(Capsule().stroke(selected ? Color.clear : palette.foreground.opacity(0.10),lineWidth:1))
    }
    @ViewBuilder private func filterFace(_ option:MarketProposalFilter,selected:Bool)->some View {
        // The selected Hypou turquoise chip stays solid to preserve its dark-label contrast.
        #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
        if #available(iOS 26.0,*), !reduceTransparency, schemeContrast == .standard, !selected {
            filterText(option,color:.primary).glassEffect(.regular.interactive(),in:Capsule())
        } else { opaqueFilter(option,selected:selected) }
        #else
        opaqueFilter(option,selected:selected)
        #endif
    }
    private func filterLabel(_ option:MarketProposalFilter)->String {
        if case let .loaded(_,counts,_) = state,let count=counts[option],count>=0 {
            return option.label+" ("+String(count)+")"
        }
        return option.label
    }
    @ViewBuilder private var bodyContent:some View {
        switch state {
        case .loading:
            ForEach(0..<2,id:\.self) { i in
                RoundedRectangle(cornerRadius:20).fill(palette.card.opacity(0.5))
                    .frame(height:154).accessibilityHidden(true).id(i)
            }
            Text("Carregando propostas…").font(palette.font(14,.medium)).foregroundColor(palette.subtle)
        case .failed:
            VStack(spacing:16) {
                Text("Não foi possível carregar as propostas.").foregroundColor(palette.foreground)
                Button("Tentar novamente",action:retry).foregroundColor(palette.primary).frame(minHeight:44)
            }.frame(maxWidth:.infinity).padding(.vertical,48)
        case let .loaded(rows,counts,hasMore):
            let shown=rows.filter{selection == .all || $0.filter == selection}
            let confirmedEmpty=shown.isEmpty && ((!hasMore && counts[selection,default:0]==0) || counts[selection]==0)
            if let row=rows.first(where:{ $0.needsConfirmation }) {
                Button {
                    selection=row.sentByMe ? .sent : .received
                    open(row.id)
                } label: {
                    VStack(alignment:.leading,spacing:4) {
                        Text("Aguardando sua confirmação").font(palette.font(14,.bold)).foregroundColor(palette.primary)
                        Text(confirmationHint(rows.filter(\.needsConfirmation).count)).font(palette.font(14,.regular)).foregroundColor(palette.subtle)
                    }.frame(maxWidth:.infinity,alignment:.leading).padding(.horizontal,16).padding(.vertical,12)
                        .background(RoundedRectangle(cornerRadius:16).fill(palette.primary.opacity(0.1)))
                        .overlay(RoundedRectangle(cornerRadius:16).stroke(palette.primary.opacity(0.25),lineWidth:1))
                }.buttonStyle(.plain).padding(.bottom,4)
            }
            if confirmedEmpty { emptyState } else {
                ForEach(shown) { row in
                    proposalCard(row)
                }
                if hasMore,let more {
                    Button("Carregar mais propostas",action:more).foregroundColor(palette.primary)
                        .frame(maxWidth:.infinity,minHeight:48)
                        .overlay(RoundedRectangle(cornerRadius:16).stroke(palette.primary.opacity(0.3),lineWidth:1))
                        .padding(.vertical,8)
                } else if shown.isEmpty {
                    Text("Não foi possível carregar este filtro.").foregroundColor(palette.subtle)
                }
            }
        }
    }
    private func confirmationHint(_ count:Int)->String {
        count == 1 ? "A outra pessoa marcou uma negociação como concluída."
            : String(count)+" negociações foram marcadas como concluídas pela outra pessoa."
    }
    private var emptyState:some View {
        VStack(spacing:0) {
            let archived=selection == .cancelled || selection == .completed
            Image(systemName:archived ? "clock.arrow.circlepath" : "repeat")
                .font(.system(size:28,weight:.medium)).foregroundColor(palette.primary.opacity(archived ? 0.55 : 0.7))
                .frame(width:64,height:64).background(RoundedRectangle(cornerRadius:16).fill(palette.primary.opacity(0.08)))
                .overlay(RoundedRectangle(cornerRadius:16).stroke(palette.primary.opacity(0.10),lineWidth:1))
                .accessibilityHidden(true).padding(.bottom,20)
            Text(selection.emptyTitle).font(palette.font(20,.bold)).foregroundColor(palette.foreground)
            Text(selection.emptyDetail).font(palette.font(14,.regular)).foregroundColor(palette.subtle).lineSpacing(3)
                .frame(maxWidth:280).padding(.top,8)
            if !archived {
                Button(action:explore) {
                    Text("Explorar itens").font(palette.font(14,.semibold)).foregroundColor(palette.selectedText)
                        .padding(.horizontal,16).frame(minHeight:48)
                        .background(RoundedRectangle(cornerRadius:12).fill(palette.primary))
                }.buttonStyle(.plain).padding(.top,24)
            }
        }.multilineTextAlignment(.center).frame(maxWidth:.infinity).padding(.horizontal,16).padding(.vertical,64)
            .accessibilityIdentifier("market.proposals.empty")
    }
    private func proposalCard(_ row:MarketProposalVisualRow)->some View {
        VStack(alignment:.leading,spacing:12) {
            HStack(spacing:8) {
                if let person=row.person {
                    avatar(row)
                    Text(person).font(palette.font(14,.semibold)).foregroundColor(palette.foreground).lineLimit(1)
                        .frame(maxWidth:.infinity,alignment:.leading).layoutPriority(1)
                } else { Spacer(minLength:0) }
                if let label=row.badge {
                    HStack(spacing:6) {
                        Circle().fill(palette.tint(row.tone)).frame(width:6,height:6).accessibilityHidden(true)
                        Text(row.needsConfirmation ? "Confirmar conclusão" : label)
                            .font(palette.font(12,.medium)).lineLimit(2)
                    }.foregroundColor(palette.tint(row.tone))
                }
                if row.hasChat,let onChat{
                    Button { onChat(row.id) } label: {
                        Label("Chat",systemImage:"bubble.left").font(palette.font(14,.semibold)).foregroundColor(palette.primary)
                            .padding(.horizontal,12).frame(minHeight:44)
                            .background(RoundedRectangle(cornerRadius:12).fill(palette.primary.opacity(0.10)))
                    }.buttonStyle(.plain).accessibilityLabel("Conversar com "+(row.person ?? "usuário"))
                }
            }.frame(maxWidth:.infinity,minHeight:44,alignment:.leading)
            Rectangle().fill(palette.foreground.opacity(0.10)).frame(height:1).accessibilityHidden(true)
            Button { open(row.id) } label: {
                HStack(spacing:12) {
                    thumbnail(row)
                    VStack(alignment:.leading,spacing:4) {
                        Text(row.person == nil && row.value == nil && row.offer == nil ? "Resumo da negociação" : (row.sentByMe ? "Você recebe" : "Seu produto"))
                            .font(palette.font(12,.medium)).foregroundColor(palette.foreground.opacity(0.65))
                        Text(row.item).font(palette.font(15,.semibold)).foregroundColor(palette.foreground).lineLimit(1)
                        if let v=row.value { Text(v).font(palette.font(14,.regular)).foregroundColor(palette.foreground.opacity(0.8)) }
                        if let o=row.offer { Text(o).font(palette.font(12,.regular)).foregroundColor(palette.foreground.opacity(0.65)).lineLimit(2) }
                    }.frame(maxWidth:.infinity,alignment:.leading)
                }.frame(minHeight:row.value != nil && row.offer != nil ? 94 : 72).contentShape(Rectangle())
            }.buttonStyle(.plain)
                .accessibilityLabel(["Abrir proposta: "+row.item,row.offer,row.person].compactMap{$0}.joined(separator:", "))
                .accessibilityIdentifier("market.proposals.card."+row.id.uuidString.lowercased())
        }.padding(16).frame(maxWidth:.infinity,alignment:.leading)
            .background(RoundedRectangle(cornerRadius:20).fill(palette.card.opacity(0.5)))
            .overlay(RoundedRectangle(cornerRadius:20).stroke(palette.foreground.opacity(0.10),lineWidth:1))
    }
    private func avatar(_ row:MarketProposalVisualRow)->some View {
        ZStack {
            Circle().fill(palette.primary.opacity(0.10))
            if let image=row.avatar { image.resizable().scaledToFill() } else {
                Text(String(row.person?.first ?? "?")).font(palette.font(12,.bold)).foregroundColor(palette.primary)
            }
        }.frame(width:36,height:36).clipShape(Circle())
            .overlay(Circle().stroke(palette.primary.opacity(row.avatar == nil ? 0.20 : 0.30),lineWidth:1))
            .accessibilityHidden(true)
    }
    private func thumbnail(_ row:MarketProposalVisualRow)->some View {
        ZStack {
            palette.muted
            if let image=row.thumbnail { image.resizable().scaledToFill() } else {
                Image(systemName:"repeat").font(.system(size:28,weight:.medium)).foregroundColor(palette.foreground.opacity(0.2))
            }
        }.frame(width:72,height:72).clipShape(RoundedRectangle(cornerRadius:12))
            .overlay(RoundedRectangle(cornerRadius:12).stroke(palette.foreground.opacity(0.10),lineWidth:1))
            .accessibilityHidden(true)
    }
}
#endif
