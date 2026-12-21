#if DEBUG
import SwiftUI

/// Disconnected rendering experiment. No KMP link, APIs, auth, storage or replicated production rules.
@main struct ExploreVisualPilotApp: App {
    var body: some Scene { WindowGroup { ExploreVisualPilot() } }
}
private struct ExploreVisualPilot: View {
    struct Row: Identifiable { let id:String; let name:String; let price:String; let category:String }
    private let rows = [
        Row(id:"bike",name:"Bicicleta de passeio",price:"R$ 780,00",category:"Esportes"),
        Row(id:"guitar",name:"Guitarra azul",price:"R$ 1.250,00",category:"Instrumentos"),
        Row(id:"books",name:"Coleção de livros",price:"R$ 90,00",category:"Livros"),
        Row(id:"fixture-4",name:"Máquina de costura",price:"R$ 1.500,00",category:"Celulares"),
        Row(id:"fixture-5",name:"Cafeteira",price:"R$ 1.600,00",category:"Carros & Motos"),
        Row(id:"fixture-6",name:"Escrivaninha",price:"R$ 1.700,00",category:"Moda"),
        Row(id:"fixture-7",name:"Violino",price:"R$ 1.800,00",category:"Itens de Casa"),
        Row(id:"fixture-8",name:"Notebook",price:"R$ 1.900,00",category:"Imóveis"),
        Row(id:"fixture-9",name:"Poltrona",price:"R$ 2.000,00",category:"Videogames"),
        Row(id:"fixture-10",name:"Monitor",price:"R$ 2.100,00",category:"Eletrônicos"),
        Row(id:"fixture-11",name:"Balcão",price:"R$ 2.200,00",category:"Esportes"),
        Row(id:"fixture-12",name:"Cômoda",price:"R$ 2.300,00",category:"Livros"),
        Row(id:"fixture-13",name:"Prancha",price:"R$ 2.400,00",category:"Instrumentos"),
        Row(id:"fixture-14",name:"Amplificador",price:"R$ 2.500,00",category:"Ferramentas"),
        Row(id:"fixture-15",name:"Estante",price:"R$ 2.600,00",category:"Outros")
    ]
    @State private var selection: Row?
    @State private var seller = false
    var body: some View {
        ZStack {
            VStack(alignment:.leading,spacing:8) {
                Text("Explorar").font(.largeTitle.bold())
                Text("Prévia visual offline · 15 anúncios fictícios").font(.caption)
                ScrollView {
                    LazyVStack(spacing:14) {
                        ForEach(rows) { row in
                            Button { selection=row } label: {
                                ExploreListingLabel(name:row.name,price:row.price,category:row.category,location:"Minas Gerais") { ExploreNoPhoto() }
                            }.buttonStyle(.plain)
                            .background(Color(uiColor:.secondarySystemBackground))
                            .clipShape(RoundedRectangle(cornerRadius:18,style:.continuous))
                            .accessibilityIdentifier("explore.item." + row.id)
                        }
                    }
                }.accessibilityIdentifier("explore.feed")
            }.padding().accessibilityHidden(selection != nil).allowsHitTesting(selection == nil)
            if let row=selection {
                VStack(alignment:.leading,spacing:12) {
                    Button("Voltar") { if seller {seller=false} else {selection=nil} }
                        .accessibilityIdentifier(seller ? "explore.back.seller" : "explore.back.detail")
                    if seller {
                        Text("Perfil de demonstração").font(.largeTitle.bold()).accessibilityIdentifier("explore.seller.fixture-author")
                        Text("Minas Gerais")
                    } else {
                        Text(row.name).font(.largeTitle.bold()).accessibilityIdentifier("explore.detail." + row.id)
                        Text(row.price); Text(row.category)
                        Button("Ver perfil do anunciante") { seller=true }.accessibilityIdentifier("explore.seller.open")
                    }
                    Spacer()
                }.padding().frame(maxWidth:.infinity,maxHeight:.infinity,alignment:.topLeading)
                 .background(Color(uiColor:.systemBackground))
            }
        }
    }
}
#endif
