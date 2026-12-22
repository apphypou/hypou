import SwiftUI

/// Native, presentation-only port of Chat/MessageList/Chamada. No provider calls or inline web UI.
enum LegacyChatStyle {
    static let bg=Color(red:28/255,green:28/255,blue:28/255)
    static let card=Color(red:38/255,green:38/255,blue:38/255)
    static let ink=Color.white
    static let primary=Color(red:15/255,green:230/255,blue:223/255)
    static let onPrimary=Color(red:0.08,green:0.08,blue:0.08)
    // Legacy dark --muted-foreground. Keep the hint opaque to avoid stacked native placeholder attenuation.
    static let composerHint=Color(.sRGB,red:0.60,green:0.60,blue:0.60,opacity:1)
    static let outgoingStamp=onPrimary.opacity(0.68)
    static let pink=Color(red:247/255,green:69/255,blue:155/255)
    static let danger=Color(red:239/255,green:68/255,blue:68/255)
    static var canvas:some View {
        bg.overlay {
            RadialGradient(colors:[primary.opacity(0.07),.clear],center:UnitPoint(x:0.06,y:-0.08),startRadius:0,endRadius:345)
        }.overlay {
            RadialGradient(colors:[pink.opacity(0.055),.clear],center:UnitPoint(x:1.04,y:0),startRadius:0,endRadius:270)
        }
    }
    @MainActor static func f(_ size:CGFloat, _ weight:Font.Weight = .regular)->Font {
        #if HYPOU_BRAND_VISUAL
        if weight == .heavy {return HypouBrand.font(size:size,weight:.extraBold)}
        if weight == .bold {return HypouBrand.font(size:size,weight:.bold)}
        if weight == .semibold {return HypouBrand.font(size:size,weight:.semibold)}
        if weight == .medium {return HypouBrand.font(size:size,weight:.medium)}
        return HypouBrand.font(size:size,weight:.regular)
        #else
        return .system(size:size,weight:weight)
        #endif
    }
    static func stamp(_ raw:String,relative:Bool=false,now:Date=Date())->String {
        let iso=ISO8601DateFormatter()
        iso.formatOptions=[.withInternetDateTime,.withFractionalSeconds]
        let fractional=iso.date(from:raw)
        iso.formatOptions=[.withInternetDateTime]
        guard let date=fractional ?? iso.date(from:raw) else{return ""}
        if relative {
            let mins=max(0,Int(now.timeIntervalSince(date)/60))
            if mins<1{return "agora"}
            if mins<60{return "\(mins) min"}
            if mins<1440{return "\(mins/60) h"}
            if mins<43200{return "\(mins/1440) d"}
        }
        let fmt=DateFormatter();fmt.locale=Locale(identifier:"pt_BR");fmt.dateFormat=relative ? "dd/MM" : "HH:mm"
        return fmt.string(from:date)
    }
}
/// Presentation cue only. Existing provider/call controls opt out by default.
enum ChatGlassControl {case regular,prominent}

struct LegacyChatIcon:View {
    let symbol:String,title:String;var size:CGFloat=44;var glyph:CGFloat=16
    var fill:Color = LegacyChatStyle.card.opacity(0.5);var tint:Color = .white.opacity(0.70)
    var border:Double=0.10
    var glass:ChatGlassControl?=nil
    let action:()->Void
    @Environment(\.isEnabled) private var isEnabled
    private var artwork:some View {
        Image(systemName:symbol).font(.system(size:glyph,weight:.medium)).foregroundStyle(tint)
            .frame(width:size,height:size)
    }
    private var legacyShape:some View {
        Circle().fill(fill).overlay(Circle().strokeBorder(.white.opacity(border)))
    }
    @ViewBuilder private var surface:some View {
        #if compiler(>=6.2) && !HYPOU_ISIM && os(iOS)
        if let glass {
            artwork.hypouNativeGlass(in:Circle(),tint:glass == .prominent ? fill:nil,interactive:isEnabled){legacyShape}
        }else{
            artwork.background {legacyShape}
        }
        #else
        artwork.background {legacyShape}
        #endif
    }
    var body:some View {
        Button(action:action){
            surface.frame(minWidth:44,minHeight:44).contentShape(Rectangle())
        }.buttonStyle(.plain).accessibilityLabel(title)
    }
}
/// The 44pt shape belongs to the Button label, not a layout wrapper outside it.
struct LegacyChatPillButton:View {
    let title:String
    var primary:Bool=false
    var glass:Bool=false
    let action:()->Void
    @Environment(\.isEnabled) private var isEnabled
    private var caption:some View {
        Text(title).font(LegacyChatStyle.f(primary ? 14:12,.bold))
            .foregroundStyle(primary ? LegacyChatStyle.onPrimary:.white.opacity(0.65))
            .fixedSize(horizontal:false,vertical:true).padding(.horizontal,16)
            .frame(minWidth:44,minHeight:44)
    }
    private var legacyShape:some View {
        Capsule().fill(primary ? LegacyChatStyle.primary:LegacyChatStyle.card.opacity(0.7))
            .overlay(Capsule().strokeBorder(.white.opacity(primary ? 0:0.1)))
    }
    @ViewBuilder private var surface:some View {
        #if compiler(>=6.2) && !HYPOU_ISIM && os(iOS)
        if glass {
            caption.hypouNativeGlass(in:Capsule(),interactive:isEnabled){legacyShape}
        }else{
            caption.background {legacyShape}
        }
        #else
        caption.background {legacyShape}
        #endif
    }
    var body:some View {
        Button(action:action){
            surface.contentShape(Rectangle())
        }.buttonStyle(.plain)
    }
}
struct LegacyChatCard:View {
    let name:String, subtitle:String, timestamp:String
    var caption:String?=nil
    var unread:Int=0
    var archived=false
    let open:()->Void
    var restore:(()->Void)?=nil
    var body:some View {
        HStack(spacing:12){
            Button(action:open){
                HStack(spacing:12){
                    Image(systemName:"shippingbox").font(.system(size:24,weight:.medium)).foregroundStyle(.white.opacity(0.65))
                        .frame(width:56,height:56).background(LegacyChatStyle.card,in:RoundedRectangle(cornerRadius:12))
                        .overlay(RoundedRectangle(cornerRadius:12).strokeBorder(.white.opacity(0.1))).accessibilityHidden(true)
                    VStack(alignment:.leading,spacing:4){
                        HStack(alignment:.firstTextBaseline,spacing:8){
                            Text(name).font(LegacyChatStyle.f(15,.bold)).lineLimit(1).frame(maxWidth:.infinity,alignment:.leading)
                                .foregroundStyle(.white.opacity(unread>0 ? 1:0.85))
                            if !timestamp.isEmpty {
                                Text(timestamp).font(LegacyChatStyle.f(12,unread>0 ? .bold:.regular))
                                    .foregroundStyle(unread>0 ? LegacyChatStyle.pink:.white.opacity(0.65))
                            }
                        }
                        HStack(spacing:8) {
                            Text(subtitle).font(LegacyChatStyle.f(14,unread>0 ? .medium:.regular)).foregroundStyle(.white.opacity(unread>0 ? 0.85:0.65)).lineLimit(1)
                            Spacer(minLength:0)
                            if unread>0 {
                                Text("\(unread)").font(LegacyChatStyle.f(12,.bold)).foregroundStyle(.white)
                                    .padding(.horizontal,6).frame(minWidth:20,minHeight:20).background(LegacyChatStyle.pink,in:Capsule())
                                    .accessibilityLabel("\(unread) não lidas")
                            }
                        }
                        if let caption {Text(caption).font(LegacyChatStyle.f(12)).foregroundStyle(.white.opacity(0.65)).lineLimit(1).padding(.top,2)}
                    }
                }.contentShape(Rectangle())
            }.buttonStyle(.plain)
            if archived,let restore {
                LegacyChatIcon(symbol:"arrow.uturn.backward",title:"Desarquivar conversa",action:restore)
            }
        }.padding(16)
            .background(LegacyChatStyle.card.opacity(unread>0 ? 0.75:0.5),in:RoundedRectangle(cornerRadius:20))
            .overlay(RoundedRectangle(cornerRadius:20).strokeBorder(.white.opacity(unread>0 ? 0.15:0.1)))
    }
}
struct LegacyChatBubbleShape:Shape {
    let mine:Bool
    func path(in r:CGRect)->Path {
        let top=min(16,min(r.width,r.height)/2),led:CGFloat=mine ? top:4,trail:CGFloat=mine ? 4:top
        var p=Path()
        p.move(to:CGPoint(x:r.minX+top,y:r.minY));p.addLine(to:CGPoint(x:r.maxX-top,y:r.minY))
        p.addQuadCurve(to:CGPoint(x:r.maxX,y:r.minY+top),control:CGPoint(x:r.maxX,y:r.minY))
        p.addLine(to:CGPoint(x:r.maxX,y:r.maxY-trail));p.addQuadCurve(to:CGPoint(x:r.maxX-trail,y:r.maxY),control:CGPoint(x:r.maxX,y:r.maxY))
        p.addLine(to:CGPoint(x:r.minX+led,y:r.maxY));p.addQuadCurve(to:CGPoint(x:r.minX,y:r.maxY-led),control:CGPoint(x:r.minX,y:r.maxY))
        p.addLine(to:CGPoint(x:r.minX,y:r.minY+top));p.addQuadCurve(to:CGPoint(x:r.minX+top,y:r.minY),control:CGPoint(x:r.minX,y:r.minY));p.closeSubpath()
        return p
    }
}
struct LegacyChatBubble<Content:View>:View {
    let own:Bool,stamp:String,read:Bool
    let content:Content
    init(own:Bool,stamp:String,read:Bool,@ViewBuilder content:()->Content){
        self.own=own;self.stamp=stamp;self.read=read;self.content=content()
    }
    var body:some View {
        VStack(alignment:own ? .trailing:.leading,spacing:4) {
            // React text-sm (14) with leading-relaxed (~23pt per line).
            content.font(LegacyChatStyle.f(14)).lineSpacing(5)
            HStack(spacing:4) {
                Text(stamp).font(LegacyChatStyle.f(12)).foregroundStyle(own ? LegacyChatStyle.outgoingStamp:.white.opacity(0.6))
                if own {
                    HStack(spacing:-3) {
                        Image(systemName:"checkmark")
                        if read{Image(systemName:"checkmark")}
                    }.font(.system(size:10,weight:.semibold))
                    .foregroundStyle(read ? Color(red:0.65,green:0.95,blue:0.99):LegacyChatStyle.onPrimary.opacity(0.55))
                    .accessibilityLabel(read ? "Lida":"Enviada")
                }
            }
        }.foregroundStyle(own ? LegacyChatStyle.onPrimary:.white)
            .padding(.horizontal,16).padding(.vertical,12).fixedSize(horizontal:false,vertical:true)
            .background(own ? LegacyChatStyle.primary:LegacyChatStyle.card,in:LegacyChatBubbleShape(mine:own))
            .overlay { if !own{LegacyChatBubbleShape(mine:false).stroke(.white.opacity(0.05),lineWidth:1)} }
    }
}

struct CallPanelSnapshot {
    var title:String, detail:String
    var allowAccept=false, allowDecline=false, allowEnd=false, allowVerify=false, allowClose=false
    var video=false, busy=false, fixture=false
    var micLabel:String?=nil,cameraLabel:String?=nil
}
struct CallPanel:View {
    let state:CallPanelSnapshot
    var accept:()->Void={}, decline:()->Void={}, end:()->Void={}, verify:()->Void={}, close:()->Void={}, toggleMic:()->Void={}, toggleCamera:()->Void={}
    var remote:AnyView?=nil
    var body:some View {
        Group {
            if state.allowAccept || state.allowDecline {
                VStack {
                    HStack(spacing:12){
                        Image(systemName:"person.fill").foregroundStyle(.white.opacity(0.6)).frame(width:48,height:48)
                            .background(.white.opacity(0.1),in:Circle()).accessibilityHidden(true)
                        VStack(alignment:.leading,spacing:4){
                            Text(state.title).font(LegacyChatStyle.f(14,.bold)).accessibilityAddTraits(.isHeader)
                            Label(state.video ? "Chamada de vídeo":"Chamada de voz",systemImage:state.video ? "video":"phone")
                                .font(LegacyChatStyle.f(12)).foregroundStyle(.white.opacity(0.6))
                            if state.fixture{Text("Demonstração local").font(LegacyChatStyle.f(11))}
                        }.frame(maxWidth:.infinity,alignment:.leading)
                        if state.allowDecline{LegacyChatIcon(symbol:"phone.down",title:"Recusar",glyph:20,fill:LegacyChatStyle.danger,tint:.white,border:0,action:decline)}
                        if state.allowAccept{LegacyChatIcon(symbol:"phone",title:"Atender",glyph:20,fill:LegacyChatStyle.primary,tint:LegacyChatStyle.onPrimary,border:0,action:accept)}
                    }.padding(.horizontal,16).padding(.vertical,12)
                     .background(LegacyChatStyle.card.opacity(0.8),in:RoundedRectangle(cornerRadius:24))
                     .overlay(RoundedRectangle(cornerRadius:24).strokeBorder(.white.opacity(0.05)))
                        .padding(.horizontal,16).padding(.top,16)
                    Spacer()
                }.background(LegacyChatStyle.bg.ignoresSafeArea())
            } else {
                VStack(spacing:0) {
                    ZStack{
                        if let remote {remote}
                        else if state.video {Color.black}
                        else {LinearGradient(colors:[LegacyChatStyle.primary.opacity(0.30),LegacyChatStyle.bg,Color(red:0.66,green:0.33,blue:0.97).opacity(0.20)],startPoint:.topLeading,endPoint:.bottomTrailing)}
                        VStack(spacing:12){
                            if state.fixture{Text("Demonstração local").font(LegacyChatStyle.f(11))}
                            if state.busy{
                                HStack(spacing:12){
                                    ProgressView().tint(LegacyChatStyle.primary).accessibilityHidden(true)
                                    Text(state.title).font(LegacyChatStyle.f(14,.semibold))
                                }.padding(.horizontal,16).padding(.vertical,12)
                                    .background(LegacyChatStyle.bg,in:Capsule())
                                    .overlay(Capsule().strokeBorder(.white.opacity(0.08)))
                                    .accessibilityElement(children:.combine).accessibilityAddTraits(.isHeader)
                            }else{
                                Text(state.title).font(LegacyChatStyle.f(14,.semibold)).accessibilityAddTraits(.isHeader)
                            }
                            if !state.detail.isEmpty{Text(state.detail).font(LegacyChatStyle.f(12)).foregroundStyle(.white.opacity(0.6))}
                            if state.allowVerify{Button("Verificar estado",action:verify).tint(LegacyChatStyle.primary)}
                            if state.allowClose{Button("Fechar",action:close).tint(LegacyChatStyle.primary)}
                        }.multilineTextAlignment(.center).padding(24)
                    }.frame(maxWidth:.infinity,maxHeight:.infinity)
                    HStack(spacing:16){
                        if let label=state.micLabel{LegacyChatIcon(symbol:label=="Silenciar" ? "mic":"mic.slash",title:label,size:48,glyph:20,action:toggleMic)}
                        if let label=state.cameraLabel{LegacyChatIcon(symbol:label=="Desligar câmera" ? "video":"video.slash",title:label,size:48,glyph:20,action:toggleCamera)}
                        if state.allowEnd{LegacyChatIcon(symbol:"phone.down",title:"Encerrar",size:56,glyph:24,fill:LegacyChatStyle.danger,tint:.white,border:0,action:end)}
                    }.padding(.horizontal,24).padding(.top,20).padding(.bottom,12).frame(maxWidth:.infinity)
                        .background(LegacyChatStyle.bg.opacity(0.8))
                }.background(LegacyChatStyle.bg.ignoresSafeArea())
            }
        }.foregroundStyle(.white).disabled(state.busy).accessibilityIdentifier("native-call-panel")
    }
}
struct CommsChatComposer:View {
    @Binding var draft:String
    @FocusState private var editing:Bool
    let accepted:Bool,pending:Bool,sending:Bool,send:()->Void
    var attach:(()->Void)?=nil
    var voice:AnyView?=nil
    private var canSend:Bool {accepted && !sending && (pending || !draft.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty)}
    private func submit(){guard canSend else{return};editing=false;send()}
    var body:some View{
        #if compiler(>=6.2) && !HYPOU_ISIM && os(iOS)
        HypouNativeGlassCluster(spacing:8){composerControls}
        #else
        composerControls
        #endif
    }
    // Only action buttons are glass. The editor keeps its readable opaque surface.
    private var composerControls:some View{
        HStack(spacing:8){
            HStack(spacing:4) {
                Group {
                    if pending {Text(draft).lineLimit(3).accessibilityLabel("Mensagem aguardando confirmação: "+draft)}
                    else {
                        ZStack(alignment:.leading){
                            if draft.isEmpty {
                                Text("Digite sua mensagem...").foregroundStyle(LegacyChatStyle.composerHint)
                                    .lineLimit(1).accessibilityHidden(true).allowsHitTesting(false)
                            }
                            TextField("Digite sua mensagem...",text:$draft,prompt:Text(verbatim:""))
                                .textFieldStyle(.plain).disabled(!accepted).focused($editing).submitLabel(.send).onSubmit(submit)
                                .accessibilityLabel("Digite sua mensagem...")
                        }.frame(maxWidth:.infinity,alignment:.leading)
                    }
                }.font(LegacyChatStyle.f(16)).foregroundStyle(.white).frame(maxWidth:.infinity,alignment:.leading)
                if let attach {
                    LegacyChatIcon(symbol:"plus",title:"Anexar mídia",fill:LegacyChatStyle.bg.opacity(0.6),glass:.regular,action:attach)
                        .disabled(!accepted || pending || sending)
                }
            }.padding(.leading,20).padding(.trailing,8).frame(minHeight:56)
                .background(LegacyChatStyle.card,in:Capsule()).overlay(Capsule().strokeBorder(.white.opacity(0.1)))
            if let voice,!pending,draft.trimmingCharacters(in:.whitespacesAndNewlines).isEmpty,!sending {voice.disabled(!accepted)}
            else{
                LegacyChatIcon(symbol:pending ? "arrow.clockwise":"paperplane",title:pending ? "Tentar novamente":"Enviar",
                               glyph:20,fill:LegacyChatStyle.primary,tint:LegacyChatStyle.onPrimary,border:0,glass:.prominent,action:submit)
                    .opacity(canSend ? 1:0.3).disabled(!canSend)
            }
        }.padding(.horizontal,16).padding(.top,12)
            .background(LegacyChatStyle.bg).overlay(alignment:.top){Rectangle().fill(.white.opacity(0.05)).frame(height:1)}
    }
}
struct VoiceNoteControls:View {
    let active:Bool,busy:Bool,note:String,start:()->Void,finish:()->Void,cancel:()->Void
    var body:some View{VStack{
        if active {HStack{
            LegacyChatIcon(symbol:"checkmark",title:"Concluir gravação",fill:LegacyChatStyle.primary,tint:LegacyChatStyle.onPrimary,border:0,glass:.prominent,action:finish)
            LegacyChatIcon(symbol:"trash",title:"Cancelar gravação",fill:LegacyChatStyle.danger,tint:.white,border:0,glass:.prominent,action:cancel)
        }}
        else {LegacyChatIcon(symbol:"mic",title:"Gravar áudio",glyph:20,fill:LegacyChatStyle.primary,tint:LegacyChatStyle.onPrimary,border:0,glass:.prominent,action:start).disabled(busy)}
        if !note.isEmpty {Text(note).font(LegacyChatStyle.f(12)).foregroundStyle(.white.opacity(0.65))}
    }}
}

/// Optional, host-supplied presentation for a verified match. Never derive match status from terms.
public struct LegacyTradeDisplay {
    public let conversation:UUID
    public let myItem:String,otherItem:String,status:String
    public init(conversation:UUID,myItem:String,otherItem:String,status:String){
        self.conversation=conversation;self.myItem=myItem;self.otherItem=otherItem;self.status=status
    }
}
struct LegacyTradeStrip:View {
    let display:LegacyTradeDisplay
    var confirm:(()->Void)?=nil, cancel:(()->Void)?=nil
    private var flag:(String,Color) {
        switch display.status {
        case "accepted":return("Em negociação",LegacyChatStyle.primary)
        case "completed":return("Troca concluída",Color(red:0.13,green:0.77,blue:0.37))
        case "rejected":return("Troca não realizada",LegacyChatStyle.pink)
        case "cancelled":return("Negociação cancelada",LegacyChatStyle.pink)
        default:return("Pendente",LegacyChatStyle.primary)
        }
    }
    private var icon:some View {
        RoundedRectangle(cornerRadius:8).fill(.white.opacity(0.07)).frame(width:40,height:40)
            .overlay {Image(systemName:"shippingbox").font(.system(size:16)).foregroundStyle(.white.opacity(0.45))}
            .overlay(RoundedRectangle(cornerRadius:8).strokeBorder(.white.opacity(0.1))).accessibilityHidden(true)
    }
    var body:some View {
        VStack(spacing:0){
            HStack(spacing:12){
                HStack(spacing:8){icon;Text(display.myItem).lineLimit(1)}.frame(maxWidth:.infinity,alignment:.leading)
                VStack(spacing:4) {
                    Image(systemName:"arrow.left.arrow.right").font(.system(size:16)).foregroundStyle(LegacyChatStyle.primary)
                        .accessibilityHidden(true)
                    Text(flag.0).font(LegacyChatStyle.f(12,.medium)).foregroundStyle(flag.1)
                        .padding(.horizontal,8).padding(.vertical,4).background(flag.1.opacity(0.1),in:Capsule())
                        .overlay(Capsule().strokeBorder(flag.1.opacity(0.2)))
                }
                HStack(spacing:8){Text(display.otherItem).lineLimit(1);icon}.frame(maxWidth:.infinity,alignment:.trailing)
            }.font(LegacyChatStyle.f(12,.semibold)).padding(.horizontal,16).padding(.vertical,12)
            if let confirm {
                Button(action:confirm){
                    Label("Já troquei, confirmar entrega",systemImage:"checkmark.circle")
                        .font(LegacyChatStyle.f(14,.bold)).foregroundStyle(LegacyChatStyle.onPrimary)
                        .frame(maxWidth:.infinity,minHeight:44).background(LegacyChatStyle.primary,in:Capsule())
                }.buttonStyle(.plain).padding(.horizontal,16).padding(.top,8)
            }
            if let cancel{
                Button("Desistir da negociação",action:cancel).font(LegacyChatStyle.f(12,.semibold))
                    .foregroundStyle(LegacyChatStyle.danger).buttonStyle(.plain).frame(minHeight:44)
            }
        }.background(LegacyChatStyle.card.opacity(0.5))
            .overlay(alignment:.bottom){Rectangle().fill(.white.opacity(0.05)).frame(height:1)}
    }
}
