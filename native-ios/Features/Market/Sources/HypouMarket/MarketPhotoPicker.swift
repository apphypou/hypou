#if os(iOS)
import SwiftUI
import UIKit
import PhotosUI
import ImageIO
import UniformTypeIdentifiers

/// Scoped PHPicker access, no library-wide permission. The picker never stages or uploads anything.
struct MarketPhotoPicker: UIViewControllerRepresentable {
    @Environment(\.dismiss) var dismiss
    let slots:Int
    let start:(UUID,@escaping ()->Void)->Void
    let finish:(UUID,Result<MarketPhotoImport,Error>)->Void
    func makeCoordinator()->Coordinator{Coordinator(parent:self)}
    func makeUIViewController(context:Context)->PHPickerViewController{
        var config=PHPickerConfiguration();config.filter = .images;config.selectionLimit=max(1,min(MarketPhotoBatch.limit,slots));config.selection = .ordered
        let picker=PHPickerViewController(configuration:config);picker.delegate=context.coordinator;return picker
    }
    func updateUIViewController(_ vc:PHPickerViewController,context:Context){}
    final class Coordinator:NSObject,@preconcurrency PHPickerViewControllerDelegate {
        let parent:MarketPhotoPicker
        init(parent:MarketPhotoPicker){self.parent=parent}
        @MainActor func picker(_ picker:PHPickerViewController,didFinishPicking results:[PHPickerResult]) {
            guard !results.isEmpty,parent.slots>0 else {parent.dismiss();return}
            let id=UUID();let parent=self.parent;let providers=results.prefix(parent.slots).map(\.itemProvider)
            let work=Task { @MainActor in
                do{let batch=try await MarketPhotoBatch.prepare(existing:MarketPhotoBatch.limit-parent.slots,selected:providers.count){i in
                    try await Self.read(providers[i])
                };parent.finish(id,.success(batch))}
                catch{parent.finish(id,.failure(error))}
            }
            parent.start(id,{work.cancel()});parent.dismiss()
        }
        private static func read(_ provider:NSItemProvider)async throws->Data{
            let box=MarketPhotoLoadBox()
            return try await withTaskCancellationHandler(operation:{
                try await withCheckedThrowingContinuation{continuation in
                    guard box.install(continuation) else{return}
                    let timeout=DispatchWorkItem{[weak box] in box?.finish(.failure(MarketError("A foto demorou para carregar.")),abort:true)}
                    DispatchQueue.global(qos:.utility).asyncAfter(deadline:.now()+40,execute:timeout)
                    let progress=provider.loadFileRepresentation(forTypeIdentifier:UTType.image.identifier){url,error in
                        // URL is temporary: decode fully inside the provider callback, before it returns.
                        let value=Result<Data,Error>{guard let url else{throw error ?? MarketError("Não foi possível abrir a foto.")};return try Self.decode(url)}
                        timeout.cancel();box.finish(value)
                    }
                    box.onAbort{timeout.cancel();progress.cancel()}
                }
            },onCancel:{box.finish(.failure(CancellationError()),abort:true)})
        }
        private static func decode(_ url:URL)throws->Data {
            let size=try url.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? Int.max
            guard (1...15*1024*1024).contains(size),let source=CGImageSourceCreateWithURL(url as CFURL,nil),let kind=CGImageSourceGetType(source) else{throw MarketError("Imagem inválida ou maior que o limite.")}
            let type=kind as String
            guard [UTType.jpeg.identifier,UTType.png.identifier,UTType.webP.identifier,UTType.heic.identifier,UTType.heif.identifier].contains(type) else{throw MarketError("Escolha JPG, PNG, WebP ou HEIC.")}
            if type != UTType.heic.identifier && type != UTType.heif.identifier && size>10*1024*1024{throw MarketError("Imagem maior que 10 MB.")}
            let options:[CFString:Any]=[kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceCreateThumbnailWithTransform:true,kCGImageSourceThumbnailMaxPixelSize:1600]
            guard let image=CGImageSourceCreateThumbnailAtIndex(source,0,options as CFDictionary),let jpeg=UIImage(cgImage:image).jpegData(compressionQuality:0.82) else{throw MarketError("Não foi possível preparar a foto.")}
            return jpeg
        }
    }
}
#endif
