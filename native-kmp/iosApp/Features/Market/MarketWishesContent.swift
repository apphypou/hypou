import SwiftUI
import Foundation

struct MarketWishDisplay:Identifiable,Equatable { let id:String,name:String,details:String,active:Bool,version:String }
struct MarketWishMarker:Equatable {let time:String,id:String}
struct MarketWishDisplayPage{let rows:[MarketWishDisplay],next:MarketWishMarker?}
protocol MarketWishesUIService {
    func page(_ before:MarketWishMarker?) async throws->MarketWishDisplayPage
    func save(_ id:String,name:String,details:String,version:String?) async throws
    func change(_ row:MarketWishDisplay,active:Bool) async throws
    func remove(_ row:MarketWishDisplay) async throws
}
struct MarketWishesContent:View {
    let service:any MarketWishesUIService
    @State private var rows:[MarketWishDisplay]=[]
    @State private var next:MarketWishMarker?
    @State private var busy=false
    @State private var loaded=false
    @State private var note=""
    @State private var editor:WishDraft?
    @State private var deleting:MarketWishDisplay?
    @State private var reloadID=0
    struct WishDraft:Identifiable{let id:String,initial:MarketWishDisplay?}
    @Environment(\.sizeCategory) private var sizeCategory
    @ScaledMetric(relativeTo:.caption) private var small:CGFloat=12
    @ScaledMetric(relativeTo:.subheadline) private var medium:CGFloat=14
    @ScaledMetric(relativeTo:.body) private var large:CGFloat=16

    var body:some View {
        ScrollView {
            LazyVStack(spacing:12) {
                Button {
                    editor=WishDraft(id:UUID().uuidString.lowercased(),initial:nil)
                } label:{
                    wishButton("Adicionar desejo",icon:"plus.circle")
                }.buttonStyle(.plain).accessibilityIdentifier("market.wishes.add").disabled(busy)
                if !note.isEmpty {
                    Text(note).font(HypouBrand.font(size:medium)).foregroundColor(HypouBrand.muted)
                        .frame(maxWidth:.infinity,alignment:.leading).accessibilityIdentifier("market.wishes.notice")
                }
                if loaded && rows.isEmpty && note.isEmpty { emptyCard }
                ForEach(rows){row in wishCard(row)}
                if busy {ProgressView("Carregando desejos").tint(HypouBrand.primary)}
                if next != nil {
                    Button("Ver mais desejos"){Task{await load(older:true)}}.frame(minHeight:44).disabled(busy)
                }
                Button("Atualizar desejos"){Task{await load(older:false)}}.frame(minHeight:44).disabled(busy)
            }.padding(.horizontal,20).padding(.vertical,12).padding(.bottom,24)
        }.background(HypouBrand.background).foregroundColor(HypouBrand.text).tint(HypouBrand.primary)
         .navigationTitle("Meus desejos").navigationBarTitleDisplayMode(.inline)
         .task(id:reloadID){await load(older:false)}
         .sheet(item:$editor){draft in MarketWishEditContent(draft:draft,save:{name,details in
            try await service.save(draft.id,name:name,details:details,version:draft.initial?.version)
         },done:{editor=nil;reloadID+=1})}
         .alert(item:$deleting){row in Alert(title:Text("Excluir este desejo?"),message:Text(row.name+" deixará de gerar avisos."),primaryButton:.destructive(Text("Excluir desejo")){Task{await change(row,remove:true)}},secondaryButton:.cancel(Text("Voltar")))}
    }
    private var emptyCard:some View {
        VStack(spacing:10) {
            Text("O que você procura?").font(HypouBrand.font(size:large,weight:.bold))
                .accessibilityAddTraits(.isHeader)
            Text("Adicione um desejo para encontrar anúncios em Explorar e receber avisos de novos matches.")
                .font(HypouBrand.font(size:medium)).foregroundColor(HypouBrand.muted).frame(maxWidth:280)
        }.multilineTextAlignment(.center).padding(20).frame(maxWidth:.infinity)
         .background(wishSurface(radius:20,fill:HypouBrand.card.opacity(0.5)))
    }
    private func wishCard(_ row:MarketWishDisplay)->some View {
        VStack(alignment:.leading,spacing:16) {
            if sizeCategory.isAccessibilityCategory {
                VStack(alignment:.leading,spacing:8){wishInfo(row);wishStatus(row)}
            } else {
                HStack(alignment:.top,spacing:12){wishInfo(row);wishStatus(row)}
            }
            if sizeCategory.isAccessibilityCategory {
                VStack(spacing:8){wishActions(row)}
            } else {
                HStack(spacing:8){wishActions(row)}
            }
        }.padding(16).frame(maxWidth:.infinity,alignment:.leading)
         .background(wishSurface(radius:20,fill:HypouBrand.card.opacity(0.5)))
    }
    private func wishInfo(_ row:MarketWishDisplay)->some View {
        VStack(alignment:.leading,spacing:4){
            Text(row.name).font(HypouBrand.font(size:large,weight:.bold))
            if !row.details.isEmpty {
                Text(row.details).font(HypouBrand.font(size:small)).foregroundColor(HypouBrand.text.opacity(0.65))
            }
        }.frame(maxWidth:.infinity,alignment:.leading)
    }
    private func wishStatus(_ row:MarketWishDisplay)->some View {
        Text(row.active ? "Aviso ativo":"Pausado").font(HypouBrand.font(size:small,weight:.bold))
            .foregroundColor(row.active ? HypouBrand.primary : HypouBrand.muted)
            .padding(.horizontal,8).padding(.vertical,4)
            .background(Capsule().fill(row.active ? HypouBrand.primary.opacity(0.10) : HypouBrand.secondary))
            .layoutPriority(1).accessibilityIdentifier("market.wish.status."+row.id)
    }
    @ViewBuilder private func wishActions(_ row:MarketWishDisplay)->some View {
        Button {editor=WishDraft(id:row.id,initial:row)} label:{wishButton("Editar",compact:true)}
            .buttonStyle(.plain).disabled(busy)
        Button {Task{await change(row,remove:false)}} label:{
            wishButton(row.active ? "Pausar aviso":"Ativar aviso",icon:row.active ? "pause":"play",compact:true)
        }.buttonStyle(.plain).disabled(busy).accessibilityIdentifier("market.wish.toggle."+row.id)
        Button(role:.destructive) {deleting=row} label:{
            Image(systemName:"trash").foregroundColor(Color(red:0.99,green:0.35,blue:0.41))
                .frame(width:44,height:44).contentShape(Rectangle())
        }.buttonStyle(.plain).disabled(busy).accessibilityLabel("Excluir desejo").accessibilityIdentifier("market.wish.delete."+row.id)
    }
    private func wishButton(_ title:String,icon:String?=nil,compact:Bool=false)->some View {
        HStack(spacing:8){
            if let icon{Image(systemName:icon).accessibilityHidden(true)}
            Text(title).multilineTextAlignment(.center)
        }.font(HypouBrand.font(size:compact ? small : medium,weight:.semibold))
         .padding(.horizontal,8).padding(.vertical,6)
         .frame(maxWidth:.infinity,minHeight:compact ? 44 : 48)
         .foregroundColor(HypouBrand.text).background(wishSurface(radius:12,fill:HypouBrand.card))
    }
    private func wishSurface(radius:CGFloat,fill:Color)->some View {
        RoundedRectangle(cornerRadius:radius).fill(fill)
            .overlay(RoundedRectangle(cornerRadius:radius).strokeBorder(HypouBrand.text.opacity(0.10),lineWidth:1))
    }
    @MainActor private func load(older:Bool) async {
        guard !busy,!older || next != nil else{return};busy=true;defer{busy=false}
        do{let p=try await service.page(older ? next:nil);try Task.checkCancellation()
            var seen=Set(older ? rows.map(\.id):[]);let fresh=p.rows.filter{seen.insert($0.id).inserted}
            rows=(older ? rows:[])+fresh;next=p.next;loaded=true;note=""
        }catch{if !Task.isCancelled{note="Não foi possível carregar os desejos. Tente atualizar."}}
    }
    @MainActor private func change(_ row:MarketWishDisplay,remove:Bool)async{
        guard !busy else{return};busy=true
        do{if remove{try await service.remove(row)}else{try await service.change(row,active:!row.active)}
            try Task.checkCancellation();busy=false;await load(older:false)
        }catch{busy=false;if !Task.isCancelled{note=error.localizedDescription}}
    }
}
private struct MarketWishEditContent:View {
    let draft:MarketWishesContent.WishDraft,save:(String,String) async throws->Void,done:()->Void
    @Environment(\.dismiss) private var dismiss
    @State private var name:String
    @State private var details:String
    @State private var busy=false
    @State private var error=""
    init(draft:MarketWishesContent.WishDraft,save:@escaping(String,String)async throws->Void,done:@escaping()->Void){
        self.draft=draft;self.save=save;self.done=done;_name=State(initialValue:draft.initial?.name ?? "");_details=State(initialValue:draft.initial?.details ?? "")
    }
    @ScaledMetric(relativeTo:.subheadline) private var labelSize:CGFloat=14
    @ScaledMetric(relativeTo:.body) private var inputSize:CGFloat=16
    var body:some View {
        NavigationView {
            ScrollView{
                VStack(alignment:.leading,spacing:16){
                    Text("Buscamos nos anúncios disponíveis e avisamos quando aparecer um novo match.")
                        .font(HypouBrand.font(size:labelSize)).foregroundColor(HypouBrand.muted)
                        .fixedSize(horizontal:false,vertical:true)
                    field("O que você procura?",placeholder:"Ex.: iPhone 15",text:$name)
                        .accessibilityIdentifier("market.wish.name")
                    field("Detalhes (opcional)",placeholder:"Ex.: 256 GB, preto, em bom estado",text:$details)
                    if !error.isEmpty{Text(error).font(HypouBrand.font(size:labelSize)).foregroundColor(HypouBrand.text)}
                    Button{Task{await submit()}} label:{
                        HStack(spacing:8){
                            if busy {ProgressView().tint(HypouBrand.onPrimary).accessibilityHidden(true)}
                            Text(busy ? "Salvando…" : draft.initial==nil ? "Adicionar desejo" : "Salvar desejo")
                        }.font(HypouBrand.font(size:labelSize,weight:.semibold)).foregroundColor(HypouBrand.onPrimary)
                         .frame(maxWidth:.infinity,minHeight:48).padding(.vertical,4)
                         .background(RoundedRectangle(cornerRadius:12).fill(HypouBrand.primary))
                    }.buttonStyle(.plain).disabled(busy).accessibilityIdentifier("market.wish.save")
                }.padding(.horizontal,24).padding(.vertical,20).disabled(busy)
            }.background(HypouBrand.background).navigationTitle(draft.initial==nil ? "Novo desejo" : "Editar desejo")
             .navigationBarTitleDisplayMode(.inline)
             .toolbar{ToolbarItem(placement:.cancellationAction){Button("Voltar"){dismiss()}.disabled(busy)}}
             .interactiveDismissDisabled(busy)
        }.navigationViewStyle(.stack).tint(HypouBrand.primary)
    }
    private func field(_ label:String,placeholder:String,text:Binding<String>)->some View {
        VStack(alignment:.leading,spacing:6){
            Text(label).font(HypouBrand.font(size:labelSize,weight:.medium)).foregroundColor(HypouBrand.text.opacity(0.8))
                .accessibilityHidden(true)
            TextField(placeholder,text:text).font(HypouBrand.font(size:inputSize)).foregroundColor(HypouBrand.text)
                .padding(.horizontal,16).padding(.vertical,8).frame(minHeight:48)
                .background(RoundedRectangle(cornerRadius:12).fill(HypouBrand.card))
                .overlay(RoundedRectangle(cornerRadius:12).strokeBorder(HypouBrand.text.opacity(0.15),lineWidth:1))
                .accessibilityLabel(label)
        }
    }
    @MainActor private func submit()async{guard !busy else{return};busy=true;defer{busy=false}
        do{try await save(name,details);try Task.checkCancellation();done()}
        catch{if !Task.isCancelled{self.error=error.localizedDescription}}
    }
}
