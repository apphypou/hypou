import CoreFoundation
import CoreText
import Foundation
import SwiftUI

/// Product theme from React 839519f: ThemeProvider picks dark unconditionally.
@MainActor enum HypouBrand {
    enum Weight: Int { case regular=400, medium=500, semibold=600, bold=700, extraBold=800 }
    static let background=Color(white:0.11)
    static let card=Color(white:0.15)
    static let secondary=Color(white:0.18)
    static let text=Color.white
    static let muted=Color(white:0.60)
    static let primary=hsl(178,0.88,0.48)
    static let pink=hsl(331,0.92,0.62)
    static let flop=hsl(331,1.0,0.58)
    static let violet=hsl(260,0.83,0.65)
    static let onPrimary=Color(white:0.08)
    static let border=Color.white.opacity(0.03)
    static let brandGradient=LinearGradient(stops:[
        .init(color:pink,location:0),.init(color:violet,location:0.52),.init(color:primary,location:1)
    ],startPoint:.leading,endPoint:.trailing)
    static let sectionPadding:CGFloat=20
    static let headerPaddingY:CGFloat=16
    static let headerSpacing:CGFloat=12
    static let cardRadius:CGFloat=20
    static let touchSize:CGFloat=44
    static let fieldMinHeight:CGFloat=48

    // Register exact variable font once, instead of synthesizing the web weights.
    private static let fontPostScriptName:String? = {
        guard let url=Bundle.main.url(forResource:"plus-jakarta-sans-variable",withExtension:"ttf"),
              let descriptors=CTFontManagerCreateFontDescriptorsFromURL(url as CFURL) as? [CTFontDescriptor],
              let descriptor=descriptors.first,
              let name=CTFontDescriptorCopyAttribute(descriptor,kCTFontNameAttribute) as? String else{return nil}
        CTFontManagerRegisterFontsForURL(url as CFURL,.process,nil)
        let loaded=CTFontCreateWithName(name as CFString,12,nil)
        return (CTFontCopyPostScriptName(loaded) as String)==name ? name:nil
    }()
    static var fontAssetAvailable:Bool {fontPostScriptName != nil}
    static func font(size:CGFloat,weight:Weight = .regular)->Font {
        guard let face=coreText(size:size,weight:weight) else{
            let fallback:Font.Weight
            switch weight {case .regular:fallback = .regular;case .medium:fallback = .medium
            case .semibold:fallback = .semibold;case .bold:fallback = .bold;case .extraBold:fallback = .heavy}
            return .system(size:size,weight:fallback)
        }
        return Font(face)
    }
    private static func coreText(size:CGFloat,weight:Weight)->CTFont? {
        guard let name=fontPostScriptName else{return nil}
        let base=CTFontCreateWithName(name as CFString,size,nil)
        var axisCode:Int32=0x77676874 // OpenType tag wght
        let axis=CFNumberCreate(kCFAllocatorDefault,.sInt32Type,&axisCode)!
        let descriptor=CTFontDescriptorCreateCopyWithVariation(CTFontCopyFontDescriptor(base),axis,CGFloat(weight.rawValue))
        return CTFontCreateWithFontDescriptor(descriptor,size,nil)
    }
    /// Used only for layout of chip wraps, with the same registered wght face as the text.
    static func measureText(_ text:String,size:CGFloat,weight:Weight)->CGFloat {
        let face=coreText(size:size,weight:weight) ?? CTFontCreateWithName("Helvetica" as CFString,size,nil)
        guard let span=CFAttributedStringCreate(kCFAllocatorDefault,text as CFString,
                [kCTFontAttributeName as String:face] as CFDictionary) else{return 0}
        return CGFloat(ceil(CTLineGetTypographicBounds(CTLineCreateWithAttributedString(span),nil,nil,nil)))
    }
    static func hsl(_ degrees:Double,_ saturation:Double,_ lightness:Double)->Color {
        let s=saturation,l=lightness,h=degrees/60
        let c=(1-abs(2*l-1))*s, x=c*(1-abs(h.truncatingRemainder(dividingBy:2)-1)),m=l-c/2
        let rgb:(Double,Double,Double)
        switch Int(h)%6 { case 0:rgb=(c,x,0);case 1:rgb=(x,c,0);case 2:rgb=(0,c,x);case 3:rgb=(0,x,c);case 4:rgb=(x,0,c);default:rgb=(c,0,x) }
        return Color(.sRGB,red:rgb.0+m,green:rgb.1+m,blue:rgb.2+m)
    }
}

/// Used by normal pages. Edge-to-edge photos intentionally cover these washes.
struct HypouBrandBackdrop:View {
    var body:some View {
        GeometryReader { geo in
            let w=geo.size.width, h=geo.size.height
            ZStack(alignment:.topLeading){
                HypouBrand.background
                glow(HypouBrand.primary.opacity(0.07),x:w*0.06,y:h * -0.08,rx:w*0.90*0.58,ry:h*0.56*0.58)
                glow(HypouBrand.pink.opacity(0.055),x:w*1.04,y:0,rx:w*0.72*0.62,ry:h*0.48*0.62)
            }.clipped()
        }.ignoresSafeArea().accessibilityHidden(true).allowsHitTesting(false)
    }
    private func glow(_ color:Color,x:CGFloat,y:CGFloat,rx:CGFloat,ry:CGFloat)->some View {
        RadialGradient(colors:[color,color.opacity(0)],center:.center,startRadius:0,endRadius:100)
            .frame(width:200,height:200).scaleEffect(x:rx/100,y:ry/100).position(x:x,y:y)
    }
}

struct HypouBrandWordmark:View {
    var size:CGFloat=24
    var body:some View {
        Group {
            if #available(iOS 16.0, *) {
                wordmark.tracking(-0.025*size)
            } else {
                wordmark
            }
        }.accessibilityElement(children:.ignore).accessibilityLabel("Hypou")
    }
    private var wordmark:some View {
        HStack(spacing:0){
            Text("hyp").foregroundStyle(HypouBrand.text)
            Text("ou").foregroundStyle(HypouBrand.primary)
                .shadow(color:HypouBrand.hsl(184,1,0.5).opacity(0.5),radius:10)
        }.font(HypouBrand.font(size:size,weight:.extraBold))
    }
}

/// Mirrors app-header and app-page-title. Explore in production has no generic page title.
struct HypouBrandHeader<Trailing:View>:View {
    let title:String
    let trailing:Trailing
    init(_ title:String,@ViewBuilder trailing:()->Trailing){self.title=title;self.trailing=trailing()}
    var body:some View {
        HStack(spacing:HypouBrand.headerSpacing){
            Text(title).font(HypouBrand.font(size:28,weight:.bold)).tracking(-0.7)
                .foregroundStyle(HypouBrand.text).accessibilityAddTraits(.isHeader)
            Spacer(minLength:0)
            trailing
        }.padding(.horizontal,HypouBrand.sectionPadding).padding(.vertical,HypouBrand.headerPaddingY)
    }
}
