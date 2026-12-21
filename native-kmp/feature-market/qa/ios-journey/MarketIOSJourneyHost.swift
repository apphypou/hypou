#if os(iOS) && DEBUG
import SwiftUI
import UIKit
import HypouShared
// Add to a disposable debug host ONLY. Use MarketIOSJourneyHost as its root view.
// Both sheets are the real production feature SwiftUI; only the repository is a no-network fixture.
struct MarketIOSJourneyHost:View {
    @State private var fixture=MarketIOSJourneyFixture()
    @State private var section=0
    @State private var photos=0
    @State private var note=""
    var body:some View {NavigationView {List{
        Section("Preparação • somente teste"){
            Text("Nenhum dado é enviado para o Hypou.")
            Button(photos==0 ? "Criar anúncio com foto de teste":"Substituir a foto de teste"){Task{await prepare()}}
                .accessibilityIdentifier("qa.market.prepare")
            Text("Fotos preparadas: "+String(photos))
        }
        Button("Abrir meu mercado"){section=1}.accessibilityIdentifier("qa.market.market")
        Button("Abrir proposta ao controle"){section=2}.accessibilityIdentifier("qa.market.offer")
        Text(note)
    }.navigationTitle("Jornada iOS de teste").sheet(isPresented:Binding(get:{section != 0},set:{if !$0{section=0}})){
        NavigationView {Group {if section==1{MarketScreen(repository:fixture,stagePhoto:stage)}
            else {MarketProposalScreen(target:UUID(uuidString:fixture.target)!,expectedSeller:UUID(uuidString:fixture.seller)!,repository:fixture,stagePhoto:stage)}}
            .toolbar{ToolbarItem(placement:.cancellationAction){Button("Fechar teste"){section=0}}}}
    }}.navigationViewStyle(.stack)}
    private func stage(_ id:String,_ bytes:Data)throws{try fixture.recordPhoto(id:id,byteCount:Int32(bytes.count))}
    @MainActor private func prepare()async{
        let image=UIGraphicsImageRenderer(size:CGSize(width:4,height:4)).image{ctx in (photos%2==0 ? UIColor.blue : UIColor.orange).setFill();ctx.fill(CGRect(x:0,y:0,width:4,height:4))}
        guard let bytes=image.jpegData(compressionQuality:0.8) else{note="Falha ao gerar JPEG de teste.";return}
        do{try await fixture.seedOrReplacePhoto(photoID:UUID().uuidString.lowercased(),byteCount:Int32(bytes.count));photos+=1;note="Anúncio local atualizado."}
        catch{note=error.localizedDescription}
    }
}
#endif
