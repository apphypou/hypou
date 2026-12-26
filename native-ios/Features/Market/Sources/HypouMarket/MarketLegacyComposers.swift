#if os(iOS)
import SwiftUI
import UIKit
import Foundation

public struct MarketVisualTheme {
    public let proposals:MarketProposalPalette
    public let composers:MarketComposerVisualStyle
    public init(proposals:MarketProposalPalette,composers:MarketComposerVisualStyle){self.proposals=proposals;self.composers=composers}
}

/// Supply the shared HypouBrand tokens and its registered Plus Jakarta Sans.
public struct MarketComposerVisualStyle {
    public let background:Color,card:Color,secondary:Color,primary:Color,foreground:Color,muted:Color,ink:Color,success:Color,pink:Color,destructive:Color
    public let font:(CGFloat,Font.Weight)->Font
    public let measureChip:(String)->CGFloat
    public init(background:Color,card:Color,secondary:Color,primary:Color,foreground:Color,muted:Color,ink:Color,
                success:Color,pink:Color,destructive:Color,font:@escaping(CGFloat,Font.Weight)->Font,
                measureChip:@escaping(String)->CGFloat) {
        self.background=background;self.card=card;self.secondary=secondary;self.primary=primary
        self.foreground=foreground;self.muted=muted;self.ink=ink;self.success=success;self.pink=pink
        self.destructive=destructive;self.font=font;self.measureChip=measureChip
    }
}
private extension MarketComposerVisualStyle {
    func surface(radius:CGFloat=12,fill:Color?=nil,line:Color?=nil)->some View {
        RoundedRectangle(cornerRadius:radius).fill(fill ?? card)
            .overlay(RoundedRectangle(cornerRadius:radius).strokeBorder(line ?? foreground.opacity(0.10),lineWidth:1))
    }
    func dashed(radius:CGFloat=16, opacity:Double=0.10)->some View {
        RoundedRectangle(cornerRadius:radius).fill(card.opacity(0.70))
            .overlay(RoundedRectangle(cornerRadius:radius).strokeBorder(foreground.opacity(opacity),style:StrokeStyle(lineWidth:1,dash:[3,3])))
    }
    func primaryLabel(_ title:String,icon:String?=nil)->some View {
        HStack(spacing:8){if let icon{Image(systemName:icon).accessibilityHidden(true)};Text(title).multilineTextAlignment(.center)}
            .font(font(14,.semibold)).foregroundColor(ink).padding(.horizontal,16).padding(.vertical,10)
            .frame(maxWidth:.infinity,minHeight:48)
            .background(RoundedRectangle(cornerRadius:12).fill(primary))
    }
}

public struct MarketOfferVisualItem:Identifiable {
    public let id:UUID,name:String,pricePerUnit:String,metadata:String,thumbnail:Image?
    public let selectedOrder:Int?,quantity:Int,available:Int
    public init(id:UUID,name:String,pricePerUnit:String,metadata:String,thumbnail:Image?=nil,selectedOrder:Int?=nil,quantity:Int=1,available:Int=1) {
        self.id=id; self.name=name; self.pricePerUnit=pricePerUnit;self.metadata=metadata;self.thumbnail=thumbnail
        self.selectedOrder=selectedOrder;self.quantity=quantity;self.available=available
    }
}
public struct MarketOfferVisualTotal {
    public enum State:Equatable { case eligible,below,above,unknown }
    public let caption:String,amount:String,note:String?,statusLabel:String?,state:State
    public init(caption:String,amount:String,note:String?=nil,statusLabel:String?=nil,state:State) {
        self.caption=caption;self.amount=amount;self.note=note;self.statusLabel=statusLabel;self.state=state
    }
}
public enum MarketOfferVisualInventory {
    case loading, failure, empty(firstTime:Bool), rows([MarketOfferVisualItem])
}

/// Render in a host-owned bottom drawer over Explore. The panel never computes eligibility,
/// submits, looks up receipts, or edits payload. The real host calls the existing explicit review.
public struct MarketLegacyOfferPanel:View {
    public let style:MarketComposerVisualStyle
    public let targetTitle:String,targetPrice:String
    public let inventory:MarketOfferVisualInventory,total:MarketOfferVisualTotal?
    public let selectedCount:Int,canSelectMore:Bool,busy:Bool,primaryEnabled:Bool,primaryTitle:String
    @Binding public var cashEnabled:Bool
    @Binding public var cash:String
    public let cashRequired:Bool
    public let onToggle:(UUID)->Void,onQuantity:(UUID,Int)->Void
    public let onCreate:()->Void,onReload:()->Void,onPrimary:()->Void,onCancel:()->Void
    public let onClear:(()->Void)?
    public let notice:String?
    #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @Environment(\.colorSchemeContrast) private var schemeContrast
    #endif
    public init(style:MarketComposerVisualStyle,targetTitle:String,targetPrice:String,inventory:MarketOfferVisualInventory,
                total:MarketOfferVisualTotal?,selectedCount:Int,canSelectMore:Bool,busy:Bool=false,primaryEnabled:Bool,
                primaryTitle:String="Revisar proposta",cashEnabled:Binding<Bool>,cash:Binding<String>,cashRequired:Bool=false,
                onToggle:@escaping(UUID)->Void,onQuantity:@escaping(UUID,Int)->Void,onCreate:@escaping()->Void,
                onReload:@escaping()->Void,onPrimary:@escaping()->Void,onCancel:@escaping()->Void,onClear:(()->Void)?=nil,notice:String?=nil) {
        self.style=style;self.targetTitle=targetTitle;self.targetPrice=targetPrice;self.inventory=inventory;self.total=total
        self.selectedCount=selectedCount;self.canSelectMore=canSelectMore;self.busy=busy;self.primaryEnabled=primaryEnabled
        self.primaryTitle=primaryTitle;self._cashEnabled=cashEnabled;self._cash=cash;self.cashRequired=cashRequired
        self.onToggle=onToggle;self.onQuantity=onQuantity;self.onCreate=onCreate;self.onReload=onReload;self.onPrimary=onPrimary;self.onCancel=onCancel;self.onClear=onClear;self.notice=notice
    }
    public var body:some View {
        VStack(spacing:0) {
            Capsule().fill(style.secondary).frame(width:100,height:8).padding(.top,16).padding(.bottom,12).accessibilityHidden(true)
            ScrollView(.vertical,showsIndicators:false) {
                VStack(spacing:12) {
                    VStack(spacing:4) {
                        Text("Você curtiu! Monte sua oferta").font(style.font(18,.bold)).foregroundColor(style.foreground)
                            .accessibilityAddTraits(.isHeader).accessibilityIdentifier("market.offer.heading")
                        VStack(spacing:2) {
                            Text("Ofereça dinheiro, até 3 itens, ou combine os dois por").font(style.font(12,.regular)).foregroundColor(style.muted)
                            Text(targetTitle+" · "+targetPrice).font(style.font(14,.bold)).foregroundColor(style.primary)
                                .accessibilityIdentifier("market.offer.target")
                        }
                    }.multilineTextAlignment(.center).frame(maxWidth:.infinity)
                    rows
                    if let notice {Text(notice).font(style.font(13,.medium)).foregroundColor(style.foreground).accessibilityIdentifier("market.offer.notice")}
                    if selectedCount>0,let onClear{
                        Button("Limpar seleção",action:onClear).font(style.font(14,.semibold)).foregroundColor(style.primary).frame(minHeight:44).disabled(busy)
                    }
                    if let total { totalCard(total) }
                    cashCard
                }.padding(.horizontal,16).padding(.bottom,8).padding(.top,4)
            }
            VStack(spacing:8) {
                Button(action:onPrimary) {
                    style.primaryLabel(busy ? "Enviando proposta…" : primaryTitle)
                }.buttonStyle(.plain).disabled(!primaryEnabled || busy).opacity(!primaryEnabled || busy ? 0.5 : 1)
                    .accessibilityIdentifier("market.offer.primary")
                cancelControl
            }.padding(.horizontal,16).padding(.bottom,16)
        }.frame(maxWidth:.infinity).background(style.background)
            .clipShape(MarketOfferDrawerChrome(topOnly:false))
            .overlay(MarketOfferDrawerChrome(topOnly:true).stroke(style.primary,lineWidth:1.5).allowsHitTesting(false))
    }
    private func cancelButton(textColor:Color)->some View {
        Button(action:onCancel) {
            Text("Cancelar").font(style.font(14,.semibold)).foregroundColor(textColor)
                .frame(maxWidth:.infinity,minHeight:44).contentShape(Rectangle())
        }
    }
    @ViewBuilder private var cancelControl:some View {
        #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
        if #available(iOS 26.0,*), !reduceTransparency, schemeContrast == .standard {
            // Only the dock's secondary action; the primary branded CTA is not glass.
            cancelButton(textColor:.primary).buttonStyle(.glass)
                .disabled(busy).accessibilityIdentifier("market.offer.cancel")
        } else { opaqueCancelControl }
        #else
        opaqueCancelControl
        #endif
    }
    private var opaqueCancelControl:some View {
        cancelButton(textColor:style.foreground.opacity(0.70)).buttonStyle(.plain)
            .disabled(busy).accessibilityIdentifier("market.offer.cancel")
    }
    @ViewBuilder private var rows:some View {
        switch inventory {
        case .loading: ProgressView("Carregando seu estoque…").padding(.vertical,32).tint(style.primary)
        case .failure:
            VStack(spacing:12) {
                Text("Não foi possível carregar seu estoque.").foregroundColor(style.foreground)
                Button("Tentar novamente",action:onReload).foregroundColor(style.primary).frame(minHeight:44)
            }.frame(maxWidth:.infinity).padding(.vertical,22)
        case let .empty(firstTime):
            VStack(spacing:12) {
                Image(systemName:firstTime ? "banknote" : "shippingbox").font(.system(size:28))
                    .foregroundColor(style.foreground.opacity(0.70)).frame(width:56,height:56)
                    .background(style.surface(radius:16,fill:style.secondary)).accessibilityHidden(true)
                Text(firstTime ? "Ofereça dinheiro ou cadastre um item" : "Nenhum item ativo")
                    .font(style.font(18,.bold)).foregroundColor(style.foreground)
                Text(firstTime ? "Você não precisa cadastrar um item para fazer uma oferta em dinheiro." : "Faça uma oferta em dinheiro ou cadastre outro item para trocar.")
                    .font(style.font(14,.regular)).foregroundColor(style.muted)
                Button(action:onCreate) {
                    Label("Cadastrar item",systemImage:"plus").font(style.font(14,.semibold)).padding(.horizontal,16).frame(minHeight:48)
                        .foregroundColor(style.foreground).background(style.surface())
                }.buttonStyle(.plain).disabled(busy)
            }.multilineTextAlignment(.center).frame(maxWidth:.infinity).padding(.vertical,20)
        case let .rows(items):
            LazyVStack(spacing:8){ForEach(items){item in itemRow(item)}}
        }
    }
    private func itemRow(_ item:MarketOfferVisualItem)->some View {
        let picked=item.selectedOrder != nil
        let unavailable = !picked && (item.available<=0 || !canSelectMore)
        return VStack(spacing:4) {
            Button { onToggle(item.id) } label: {
                HStack(spacing:12) {
                    ZStack(alignment:.topLeading) {
                        RoundedRectangle(cornerRadius:8).fill(style.secondary)
                        if let thumbnail=item.thumbnail { thumbnail.resizable().scaledToFill() }
                        else { Image(systemName:"shippingbox").foregroundColor(style.muted).frame(maxWidth:.infinity,maxHeight:.infinity) }
                        if let order=item.selectedOrder {
                            Text(String(order)).font(style.font(12,.bold)).foregroundColor(style.ink).frame(width:20,height:20)
                                .background(Circle().fill(style.primary)).padding(4)
                        }
                    }.frame(width:56,height:56).clipShape(RoundedRectangle(cornerRadius:8)).accessibilityHidden(true)
                    VStack(alignment:.leading,spacing:4) {
                        Text(item.name).font(style.font(14,.semibold)).foregroundColor(style.foreground)
                        Text(item.pricePerUnit).font(style.font(12,.semibold)).foregroundColor(style.foreground)
                        Text(item.metadata).font(style.font(12,.regular)).foregroundColor(style.muted)
                    }.frame(maxWidth:.infinity,alignment:.leading)
                    Circle().fill(picked ? style.primary : Color.clear)
                        .overlay(Circle().strokeBorder(style.foreground.opacity(picked ? 0 : 0.20),lineWidth:2))
                        .overlay { if picked {Image(systemName:"checkmark").font(.system(size:11,weight:.bold)).foregroundColor(style.ink)} }
                        .frame(width:20,height:20).accessibilityHidden(true)
                }.padding(12).background(style.surface(fill:picked ? style.primary.opacity(0.10):style.card,
                                                       line:picked ? style.primary : style.foreground.opacity(0.1)))
            }.buttonStyle(.plain).disabled(busy || unavailable).opacity(unavailable ? 0.4 : 1)
                .accessibilityAddTraits(picked ? [.isSelected]:[])
                .accessibilityLabel("Selecionar "+item.name)
                .accessibilityIdentifier("market.offer.item."+item.id.uuidString.lowercased())
            if picked && item.available>1 {
                Stepper("Quantidade de "+item.name+": "+String(item.quantity),value:Binding(
                    get:{item.quantity},set:{onQuantity(item.id,$0)}),in:1...item.available)
                    .font(style.font(13,.medium)).foregroundColor(style.foreground).padding(.horizontal,12).disabled(busy)
            }
        }
    }
    private func totalCard(_ value:MarketOfferVisualTotal)->some View {
        let tint:Color
        switch value.state {case .eligible:tint=style.success;case .below,.above:tint=style.pink;case .unknown:tint=style.muted}
        return HStack(spacing:8) {
            VStack(alignment:.leading,spacing:4) {
                Text(value.caption).font(style.font(12,.medium)).foregroundColor(style.muted)
                Text(value.amount).font(style.font(16,.bold)).foregroundColor(value.state == .below ? style.pink : style.foreground)
                    .accessibilityIdentifier("market.offer.total")
                if let note=value.note { Text(note).font(style.font(12,.regular)).foregroundColor(style.muted) }
            }.frame(maxWidth:.infinity,alignment:.leading)
            if let label=value.statusLabel {
                Text(label).font(style.font(12,.medium)).multilineTextAlignment(.center).foregroundColor(tint)
                    .padding(.horizontal,10).padding(.vertical,4).background(Capsule().fill(tint.opacity(0.15)))
            }
        }.padding(.horizontal,16).padding(.vertical,10).background(style.surface())
    }
    private var cashCard:some View {
        VStack(alignment:.leading,spacing:8) {
            let title=cashRequired ? "Oferta em dinheiro" : selectedCount>0 ? "Completar com dinheiro" : "Oferecer dinheiro"
            if cashRequired {
                cashLabel(title)
            }else{
                Toggle(isOn:$cashEnabled) { cashLabel(title) }
                    .toggleStyle(.switch).tint(style.primary).disabled(busy).accessibilityIdentifier("market.offer.cash.switch")
            }
            if cashRequired || cashEnabled {
                TextField("R$ 0,00",text:$cash).font(style.font(16,.semibold)).foregroundColor(style.foreground)
                    .keyboardType(.decimalPad).padding(.horizontal,16).frame(minHeight:48).background(style.surface()).disabled(busy)
                    .accessibilityLabel("Valor da oferta em dinheiro").accessibilityIdentifier("market.offer.cash.amount")
                Text("O Hypou não processa pagamentos. Esse valor fica registrado como combinado entre vocês.")
                    .font(style.font(12,.regular)).foregroundColor(style.muted)
            }
        }.padding(.horizontal,16).padding(.vertical,12).frame(minHeight:46).background(style.surface())
    }
    private func cashLabel(_ text:String)->some View {
        HStack(spacing:8) {Image(systemName:"banknote").foregroundColor(style.primary).accessibilityHidden(true)
            Text(text).font(style.font(14,.bold)).foregroundColor(style.foreground)}
    }
}

private struct MarketOfferDrawerChrome:Shape {
    let topOnly:Bool
    func path(in rect:CGRect)->Path {
        let r=min(18,min(rect.height,rect.width)*0.5)
        var p=Path()
        p.move(to:CGPoint(x:rect.minX,y:rect.minY+r))
        p.addQuadCurve(to:CGPoint(x:rect.minX+r,y:rect.minY),control:CGPoint(x:rect.minX,y:rect.minY))
        p.addLine(to:CGPoint(x:rect.maxX-r,y:rect.minY))
        p.addQuadCurve(to:CGPoint(x:rect.maxX,y:rect.minY+r),control:CGPoint(x:rect.maxX,y:rect.minY))
        if !topOnly {
            p.addLine(to:CGPoint(x:rect.maxX,y:rect.maxY))
            p.addLine(to:CGPoint(x:rect.minX,y:rect.maxY));p.closeSubpath()
        }
        return p
    }
}

public struct MarketListingVisualChoice:Identifiable {
    public let id:String,label:String
    public init(_ id:String,_ label:String){self.id=id;self.label=label}
}
public struct MarketListingVisualPhoto:Identifiable {
    public let id:UUID,image:Image?
    public let previewURL:URL?
    public let canAdjust:Bool
    /// A preview is a read-only affordance, not an advertised crop or media upload.
    public let canPreview:Bool
    public init(id:UUID,image:Image?=nil,canAdjust:Bool=true,canPreview:Bool=false,previewURL:URL?=nil){
        self.id=id;self.image=image;self.previewURL=previewURL;self.canAdjust=canAdjust;self.canPreview=canPreview
    }
}
/// Only binds rendered values. The host owns all validation, unsaved-changes confirmation,
/// image import and explicit publish actions. No file I/O, receipt handling or backend.
public struct MarketLegacyListingEditor:View {
    public let style:MarketComposerVisualStyle,photos:[MarketListingVisualPhoto]
    public let categories:[MarketListingVisualChoice],conditions:[MarketListingVisualChoice]
    @Binding public var name:String
    @Binding public var category:String
    @Binding public var condition:String
    @Binding public var details:String
    @Binding public var location:String
    @Binding public var stock:Int
    @Binding public var price:String
    public let busy:Bool,canSubmit:Bool,buttonTitle:String
    public let fieldsLocked:Bool
    public let isEditing:Bool
    public let minimumStock:Int
    public let extraFields:AnyView?
    public let notice:String?
    public let onBack:()->Void,onAddPhotos:()->Void,onAdjust:(UUID)->Void,onRemove:(UUID)->Void,onSubmit:()->Void
    public let onPreview:((UUID)->Void)?
    public let onVideo:(()->Void)?
    public let onSuggest:(()->Void)?
    public let onRules:(()->Void)?
    #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    @Environment(\.colorSchemeContrast) private var schemeContrast
    #endif
    public init(style:MarketComposerVisualStyle,photos:[MarketListingVisualPhoto],categories:[MarketListingVisualChoice],
                conditions:[MarketListingVisualChoice],name:Binding<String>,category:Binding<String>,condition:Binding<String>,
                details:Binding<String>,location:Binding<String>,stock:Binding<Int>,price:Binding<String>,busy:Bool=false,
                canSubmit:Bool,buttonTitle:String="Cadastrar Item",notice:String?=nil,onBack:@escaping()->Void,
                onAddPhotos:@escaping()->Void,onAdjust:@escaping(UUID)->Void,onRemove:@escaping(UUID)->Void,
                onSubmit:@escaping()->Void,onVideo:(()->Void)?=nil,onSuggest:(()->Void)?=nil,onRules:(()->Void)?=nil,
                fieldsLocked:Bool=false,minimumStock:Int=1,extraFields:AnyView?=nil,onPreview:((UUID)->Void)?=nil,
                isEditing:Bool=false) {
        self.style=style;self.photos=photos;self.categories=categories;self.conditions=conditions
        self._name=name;self._category=category;self._condition=condition;self._details=details;self._location=location
        self._stock=stock;self._price=price;self.busy=busy;self.canSubmit=canSubmit;self.buttonTitle=buttonTitle;self.notice=notice
        self.onBack=onBack;self.onAddPhotos=onAddPhotos;self.onAdjust=onAdjust;self.onRemove=onRemove;self.onSubmit=onSubmit
        self.onVideo=onVideo;self.onSuggest=onSuggest;self.onRules=onRules
        self.fieldsLocked=fieldsLocked;self.minimumStock=max(1,min(9999,minimumStock));self.extraFields=extraFields;self.onPreview=onPreview;self.isEditing=isEditing
    }
    public var body:some View {
        VStack(alignment:.leading,spacing:0) {
            HStack(spacing:12) {
                Button(action:onBack) { backControlFace.contentShape(Rectangle()) }
                    .buttonStyle(.plain).accessibilityLabel("Voltar").disabled(busy)
                Text(isEditing ? "Editar Item" : "Cadastrar Item").font(style.font(20,.semibold)).tracking(-0.5).foregroundColor(style.foreground)
                    .accessibilityAddTraits(.isHeader).accessibilityIdentifier("market.editor.heading")
            }.padding(.horizontal,20).padding(.vertical,16)
            ScrollView(.vertical,showsIndicators:false) {
              VStack(alignment:.leading,spacing:24) {
                VStack(alignment:.leading,spacing:24) {
                    gallery
                    if let onVideo { video(onVideo) }
                    VStack(alignment:.leading,spacing:20) {
                        labeled("Nome do Item"){line("Ex: iPhone 14 Pro Max 256GB",value:$name,id:"name")}
                        labeled("Categoria"){MarketEditorChipGroup(choices:categories,selected:$category,style:style)}
                        labeled("Condição"){MarketEditorChipGroup(choices:conditions,selected:$condition,style:style)}
                        labeled("Descrição"){ descriptionField }
                        labeled("Localização"){line("Buscar cidade",value:$location,id:"location")}
                        stockField
                        valueField
                    }
                }.disabled(busy || fieldsLocked)
                if let extraFields { extraFields }
              }.padding(.horizontal,20).padding(.bottom,24)
            }.accessibilityIdentifier("market.editor.scroll")
            footer
        }.frame(maxWidth:.infinity,maxHeight:.infinity).background(style.background)
    }
    private func backIcon(color:Color)->some View {
        Image(systemName:"arrow.left").font(.system(size:20,weight:.medium)).foregroundColor(color)
            .frame(width:44,height:44)
    }
    @ViewBuilder private var backControlFace:some View {
        #if os(iOS) && compiler(>=6.2) && !HYPOU_ISIM
        if #available(iOS 26.0,*), !reduceTransparency, schemeContrast == .standard {
            backIcon(color:.primary).glassEffect(.regular.interactive(!busy),in:Circle())
        } else { opaqueBackIcon }
        #else
        opaqueBackIcon
        #endif
    }
    private var opaqueBackIcon:some View {
        backIcon(color:style.foreground.opacity(0.80))
            .background(Circle().fill(style.foreground.opacity(0.04)))
            .overlay(Circle().strokeBorder(style.foreground.opacity(0.10),lineWidth:1))
    }
    private func labeled<Content:View>(_ name:String,@ViewBuilder content:()->Content)->some View {
        VStack(alignment:.leading,spacing:8) { 
            Text(name).font(style.font(14,.medium)).foregroundColor(style.foreground.opacity(0.80))
            content()
        }
    }
    private func line(_ placeholder:String,value:Binding<String>,id:String,numeric:Bool=false)->some View {
        TextField(placeholder,text:value).font(style.font(16,.regular)).foregroundColor(style.foreground)
            .keyboardType(numeric ? .decimalPad:.default).padding(.horizontal,16).padding(.vertical,8).frame(minHeight:48)
            .background(style.surface(line:style.foreground.opacity(0.15))).accessibilityIdentifier("market.editor."+id)
    }
    private var gallery:some View {
        VStack(alignment:.leading,spacing:12) {
            Text("Fotos do Item").font(style.font(14,.medium)).foregroundColor(style.foreground.opacity(0.80))
            if !isEditing {
              HStack(alignment:.top,spacing:12) {
                Image(systemName:"photo.on.rectangle").font(.system(size:16)).foregroundColor(style.primary)
                    .frame(width:32,height:32).accessibilityHidden(true)
                VStack(alignment:.leading,spacing:4){
                    Text("Mais fotos, mais chances").font(style.font(14,.bold)).foregroundColor(style.foreground)
                    Text("Mostre o item inteiro, em boa luz e sem filtros. Mais fotos aumentam suas chances de conseguir um Hypou.")
                        .font(style.font(12,.regular)).foregroundColor(style.muted).lineSpacing(2)
                }.frame(maxWidth:.infinity,alignment:.leading)
              }.padding(.horizontal,12).padding(.vertical,8)
               .background(style.surface(radius:16,fill:style.primary.opacity(0.08),line:style.primary.opacity(0.20)))
            }
            if photos.isEmpty && !isEditing {
                Button(action:onAddPhotos) {
                    VStack(spacing:8) {
                        Image(systemName:"camera").foregroundColor(style.primary.opacity(0.60)).font(.system(size:28))
                            .frame(width:56,height:56).background(Circle().fill(style.secondary)).accessibilityHidden(true)
                        Text("Adicionar fotos").font(style.font(14,.bold)).foregroundColor(style.foreground)
                        Text("Recomendado mínimo 3 fotos · Até 10 fotos").font(style.font(12,.regular)).foregroundColor(style.muted)
                    }.frame(maxWidth:.infinity,minHeight:176).background(style.dashed(opacity:0.25))
                }.buttonStyle(.plain).accessibilityIdentifier("market.editor.photo.add")
            }else{
                ScrollView(.horizontal,showsIndicators:false) {
                    HStack(spacing:12) {
                        ForEach(Array(photos.enumerated()),id:\.element.id){index,photo in
                            photoTile(photo,index:index)
                        }
                        if photos.count<10 {
                            Button(action:onAddPhotos) {
                                Image(systemName:"plus").font(.system(size:24,weight:.medium)).foregroundColor(style.primary.opacity(0.60))
                                    .frame(width:96,height:96).background(style.dashed())
                            }.buttonStyle(.plain).accessibilityLabel("Adicionar fotos").accessibilityIdentifier("market.editor.photo.add")
                        }
                    }.padding(.top,4).padding(.trailing,4)
                }.frame(height:100)
            }
        }
    }
    private func photoTile(_ photo:MarketListingVisualPhoto,index:Int)->some View {
        ZStack(alignment:.topTrailing) {
            let canOpenPhoto=photo.canAdjust || (photo.canPreview && onPreview != nil)
            let actionLabel=photo.canAdjust ? "Ajustar" : "Ampliar"
            let imageTile = ZStack(alignment:.bottomLeading) {
                    RoundedRectangle(cornerRadius:16).fill(style.secondary)
                    if let image=photo.image {
                        image.resizable().scaledToFill()
                    } else if let url=photo.previewURL {
                        AsyncImage(url:url){image in image.resizable().scaledToFill()} placeholder:{ existingPhotoPlaceholder }
                    } else {
                        existingPhotoPlaceholder
                    }
                    if canOpenPhoto {
                        Text(actionLabel).font(style.font(12,.bold)).foregroundColor(.white)
                            .padding(.horizontal,8).padding(.vertical,3).background(Capsule().fill(Color.black.opacity(0.55))).padding(4)
                    }
            }.frame(width:96,height:96).clipShape(RoundedRectangle(cornerRadius:16))
                .overlay(RoundedRectangle(cornerRadius:16).strokeBorder(style.primary.opacity(0.3),lineWidth:1))
            let photoNumber=index==0 ? "foto da capa" : "foto "+String(index+1)
            if canOpenPhoto {
                Button { if photo.canAdjust {onAdjust(photo.id)} else {onPreview?(photo.id)} } label: {imageTile}
                    .buttonStyle(.plain).accessibilityLabel(actionLabel+" "+photoNumber)
                    .accessibilityIdentifier("market.editor.photo.preview."+photo.id.uuidString.lowercased())
            }else {imageTile.accessibilityLabel(photoNumber)}
            Button { onRemove(photo.id) } label: {
                Image(systemName:"xmark").font(.system(size:11,weight:.medium)).foregroundColor(.white)
                    .frame(width:24,height:24).background(Circle().fill(style.destructive))
                    .frame(width:44,height:44,alignment:.topTrailing).contentShape(Rectangle())
            }.buttonStyle(.plain).accessibilityLabel("Remover foto "+String(index+1))
        }
    }
    private var existingPhotoPlaceholder:some View {
        Image(systemName:"photo").foregroundColor(style.muted).frame(maxWidth:.infinity,maxHeight:.infinity)
    }
    private func video(_ action:@escaping()->Void)->some View {
        labeled("Vídeo do item (opcional)") {
            Button(action:action) {
                HStack(spacing:12) {
                    Image(systemName:"video").font(.system(size:20)).foregroundColor(style.primary.opacity(0.6))
                        .frame(width:40,height:40).background(Circle().fill(style.secondary)).accessibilityHidden(true)
                    VStack(alignment:.leading,spacing:4){
                        Text("Adicionar vídeo").font(style.font(14,.bold)).foregroundColor(style.foreground)
                        Text("Apenas 1 vídeo por item · Até 50MB").font(style.font(12,.regular)).foregroundColor(style.muted)
                    }
                }.frame(maxWidth:.infinity,minHeight:78).background(style.dashed())
            }.buttonStyle(.plain).accessibilityIdentifier("market.editor.video.add")
        }
    }
    private var descriptionField:some View {
        VStack(alignment:.trailing,spacing:4) {
            ZStack(alignment:.topLeading){
                if details.isEmpty { Text("Detalhes sobre tempo de uso, acessórios inclusos, etc...").font(style.font(16,.regular))
                    .foregroundColor(style.foreground.opacity(0.6)).padding(.horizontal,16).padding(.vertical,12).allowsHitTesting(false) }
                TextEditor(text:$details).font(style.font(16,.regular)).foregroundColor(style.foreground)
                    .padding(.horizontal,10).padding(.vertical,4).frame(minHeight:96)
                    .modifier(MarketEditorTransparentTextSurface())
                    .accessibilityLabel("Descrição").accessibilityIdentifier("market.editor.description")
            }.background(style.surface(line:style.foreground.opacity(0.15)))
            Text(String(details.count)+"/5000").font(style.font(12,.regular)).foregroundColor(style.muted)
        }
    }
    private var stockField:some View {
        labeled("Quantidade em estoque") {
            Stepper(String(stock),value:$stock,in:minimumStock...9999).font(style.font(16,.semibold))
                .foregroundColor(style.foreground).padding(.horizontal,16).frame(minHeight:48).background(style.surface())
                .accessibilityLabel("Quantidade em estoque")
            Text((isEditing ? "Inclua as unidades reservadas no total. " : "") +
                 "Unidades iguais deste item. O valor informado é por unidade. O saldo diminui quando a troca é concluída.")
                .font(style.font(12,.regular)).foregroundColor(style.muted)
        }
    }
    private var valueField:some View {
        labeled("Valor de mercado por unidade") {
            HStack(spacing:8) {
                line("R$ 0,00",value:$price,id:"price",numeric:true)
                if let onSuggest {
                    Button(action:onSuggest){
                        Label("Sugerir",systemImage:"chart.line.uptrend.xyaxis").font(style.font(14,.semibold))
                            .foregroundColor(style.foreground).padding(.horizontal,12).frame(minHeight:48).background(style.surface())
                    }.buttonStyle(.plain).disabled(name.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty || category.isEmpty)
                }
            }
        }
    }
    private var footer:some View {
        VStack(spacing:8) {
            if let notice {Text(notice).font(style.font(12,.regular)).foregroundColor(style.muted).multilineTextAlignment(.center)}
            if let onRules {Button(action:onRules) {
                Text("Ver regras").underline().font(style.font(12,.medium)).foregroundColor(style.muted).frame(minHeight:44)
            }.buttonStyle(.plain)}
            Button(action:onSubmit) {style.primaryLabel(buttonTitle,icon:busy ? nil:"checkmark")}
                .buttonStyle(.plain).disabled(!canSubmit || busy).opacity(!canSubmit || busy ? 0.5 : 1)
                .accessibilityIdentifier("market.editor.submit")
        }.padding(.horizontal,20).padding(.top,12).padding(.bottom,8).background(style.background)
            .overlay(alignment:.top){Rectangle().fill(style.foreground.opacity(0.08)).frame(height:1)}
    }
}
private struct MarketEditorTransparentTextSurface:ViewModifier {
    func body(content:Content)->some View {
        if #available(iOS 16,*) {content.scrollContentBackground(.hidden)} else {content}
    }
}

private struct MarketEditorChipGroup:View {
    let choices:[MarketListingVisualChoice]
    @Binding var selected:String
    let style:MarketComposerVisualStyle
    @State private var lineWidth:CGFloat=0
    @ScaledMetric(relativeTo:.subheadline) private var scale:CGFloat=1
    var body:some View {
        VStack(alignment:.leading,spacing:8) {
            ForEach(Array(lines().enumerated()),id:\.offset){_,row in
                HStack(spacing:8) {
                    ForEach(row){choice in
                        let active=selected==choice.id
                        Button {selected=choice.id} label: {
                            Text(choice.label).font(style.font(14,.medium)).lineLimit(1)
                                .foregroundColor(active ? style.ink : style.foreground.opacity(0.70))
                                .frame(width:width(choice)).frame(minHeight:44).background(Capsule().fill(active ? style.primary:style.card.opacity(0.8)))
                                .overlay(Capsule().strokeBorder(active ? Color.clear:style.foreground.opacity(0.10),lineWidth:1))
                        }.buttonStyle(.plain).accessibilityAddTraits(active ? [.isSelected] : [])
                    }
                }
            }
        }.frame(maxWidth:.infinity,alignment:.leading)
            .background(GeometryReader { proxy in Color.clear.preference(key:MarketEditorLineWidth.self,value:proxy.size.width) })
            .onPreferenceChange(MarketEditorLineWidth.self){lineWidth=$0}
    }
    private func width(_ c:MarketListingVisualChoice)->CGFloat {
        let desired=ceil(style.measureChip(c.label)*scale)+30
        return lineWidth>0 ? min(desired,lineWidth) : desired
    }
    private func lines()->[[MarketListingVisualChoice]] {
        var result:[[MarketListingVisualChoice]]=[];var row:[MarketListingVisualChoice]=[];var used:CGFloat=0
        for c in choices {
            let n=width(c)
            if !row.isEmpty && used+8+n>max(0,lineWidth){result.append(row);row=[];used=0}
            used += (row.isEmpty ? 0:8)+n;row.append(c)
        }
        if !row.isEmpty{result.append(row)}
        return result
    }
}
private struct MarketEditorLineWidth:PreferenceKey {
    static var defaultValue:CGFloat=0
    static func reduce(value:inout CGFloat,nextValue:()->CGFloat){value=max(value,nextValue())}
}
#endif
