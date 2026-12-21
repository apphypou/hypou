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
    var body:some View {List{
        Section { Text("Receba avisos quando aparecer um anúncio que combine com o que você procura.")
            Button("Adicionar desejo"){editor=WishDraft(id:UUID().uuidString.lowercased(),initial:nil)}
                .accessibilityIdentifier("market.wishes.add").disabled(busy)
        } header:{Text("Meus desejos")}
        if !note.isEmpty{Text(note).accessibilityIdentifier("market.wishes.notice")}
        if loaded && rows.isEmpty{Text("Você ainda não tem desejos.")}
        ForEach(rows){row in
            VStack(alignment:.leading,spacing:8){Text(row.name).bold()
                if !row.details.isEmpty{Text(row.details)}
                Text(row.active ? "Aviso ativo":"Pausado").accessibilityIdentifier("market.wish.status."+row.id)
                HStack{Button("Editar"){editor=WishDraft(id:row.id,initial:row)}
                    Button(row.active ? "Pausar aviso":"Ativar aviso"){Task{await change(row,remove:false)}}
                        .accessibilityIdentifier("market.wish.toggle."+row.id)
                    Button("Excluir"){deleting=row}.accessibilityIdentifier("market.wish.delete."+row.id)
                }.buttonStyle(.borderless).disabled(busy)
            }.padding(.vertical,4)
        }
        if busy{ProgressView("Carregando desejos")}
        if next != nil {Button("Ver mais desejos"){Task{await load(older:true)}}.disabled(busy)}
        Button("Atualizar desejos"){Task{await load(older:false)}}.disabled(busy)
    }.navigationTitle("Meus desejos").task(id:reloadID){await load(older:false)}
    .sheet(item:$editor){draft in MarketWishEditContent(draft:draft,save:{name,details in
        try await service.save(draft.id,name:name,details:details,version:draft.initial?.version)
    },done:{editor=nil;reloadID+=1})}
    .alert(item:$deleting){row in Alert(title:Text("Excluir este desejo?"),message:Text(row.name+" deixará de gerar avisos."),primaryButton:.destructive(Text("Excluir desejo")){Task{await change(row,remove:true)}},secondaryButton:.cancel(Text("Voltar")))}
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
    var body:some View {NavigationView{Form{
        TextField("Produto desejado",text:$name).accessibilityIdentifier("market.wish.name")
        TextField("Detalhes opcionais",text:$details)
        if !error.isEmpty{Text(error)}
        Button("Salvar desejo"){Task{await submit()}}.disabled(busy).accessibilityIdentifier("market.wish.save")
    }.disabled(busy).navigationTitle(draft.initial==nil ? "Adicionar desejo":"Editar desejo")
     .toolbar{Button("Voltar"){dismiss()}.disabled(busy)}.interactiveDismissDisabled(busy)}}
    @MainActor private func submit()async{guard !busy else{return};busy=true;defer{busy=false}
        do{try await save(name,details);try Task.checkCancellation();done()}
        catch{if !Task.isCancelled{self.error=error.localizedDescription}}
    }
}
