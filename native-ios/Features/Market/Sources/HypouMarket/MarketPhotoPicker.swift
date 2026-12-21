#if os(iOS)
import SwiftUI
import PhotosUI
import ImageIO
import UniformTypeIdentifiers

/// PHPicker grants access only to the user's selected image; no library-wide permission.
struct MarketPhotoPicker: UIViewControllerRepresentable {
    @Environment(\.dismiss) var dismiss
    let start: () -> Void
    let finish: (Result<Data,Error>) -> Void
    func makeCoordinator() -> Coordinator { Coordinator(parent:self) }
    func makeUIViewController(context:Context) -> PHPickerViewController {
        var config=PHPickerConfiguration(); config.filter = .images; config.selectionLimit=1
        let picker=PHPickerViewController(configuration:config); picker.delegate=context.coordinator; return picker
    }
    func updateUIViewController(_ vc:PHPickerViewController,context:Context) {}
    final class Coordinator: NSObject, PHPickerViewControllerDelegate {
        let parent:MarketPhotoPicker
        init(parent:MarketPhotoPicker) { self.parent=parent }
        func picker(_ picker:PHPickerViewController,didFinishPicking results:[PHPickerResult]) {
            guard let provider=results.first?.itemProvider else { parent.dismiss(); return }
            parent.start(); parent.dismiss()
            provider.loadFileRepresentation(forTypeIdentifier:UTType.image.identifier) { url,error in
                let result=Result<Data,Error> {
                    guard let url else { throw error ?? MarketError("Não foi possível abrir a foto.") }
                    let size=try url.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? Int.max
                    guard size <= 15*1024*1024,
                          let source=CGImageSourceCreateWithURL(url as CFURL,nil),
                          let kind=CGImageSourceGetType(source) else { throw MarketError("Imagem inválida ou maior que o limite.") }
                    let type=kind as String
                    guard [UTType.jpeg.identifier,UTType.png.identifier,UTType.webP.identifier,UTType.heic.identifier,UTType.heif.identifier].contains(type) else { throw MarketError("Escolha uma imagem JPG, PNG, WebP ou HEIC.") }
                    if type != UTType.heic.identifier && type != UTType.heif.identifier && size > 10*1024*1024 { throw MarketError("Imagem maior que 10 MB.") }
                    let opts:[CFString:Any]=[kCGImageSourceCreateThumbnailFromImageAlways:true,kCGImageSourceCreateThumbnailWithTransform:true,kCGImageSourceThumbnailMaxPixelSize:1600]
                    guard let image=CGImageSourceCreateThumbnailAtIndex(source,0,opts as CFDictionary),
                          let jpeg=UIImage(cgImage:image).jpegData(compressionQuality:0.82) else { throw MarketError("Não foi possível preparar a foto.") }
                    return jpeg
                }
                DispatchQueue.main.async { self.parent.finish(result) }
            }
        }
    }
}
#endif
