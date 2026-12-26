#if os(iOS)
import AVFoundation
import Foundation
import PhotosUI
import SwiftUI
import UniformTypeIdentifiers

/// Standalone preparation component. Deliberately not enabled in the listing editor until
/// the replacement/moderation receipt and owner-bound durable transaction have been approved.
struct MarketVideoPicker:UIViewControllerRepresentable {
    @Environment(\.dismiss) var dismiss
    let start:(UUID,@escaping ()->Void)->Void
    let finish:(UUID,Result<MarketPreparedVideo,Error>)->Void
    func makeCoordinator()->Coordinator{Coordinator(parent:self)}
    func makeUIViewController(context:Context)->PHPickerViewController{
        var config=PHPickerConfiguration();config.filter = .videos;config.selectionLimit=1
        config.preferredAssetRepresentationMode = .current
        let picker=PHPickerViewController(configuration:config);picker.delegate=context.coordinator;return picker
    }
    func updateUIViewController(_ controller:PHPickerViewController,context:Context){}
    final class Coordinator:NSObject,@preconcurrency PHPickerViewControllerDelegate {
        let parent:MarketVideoPicker
        init(parent:MarketVideoPicker){self.parent=parent}
        @MainActor func picker(_ picker:PHPickerViewController,didFinishPicking results:[PHPickerResult]){
            guard let provider=results.first?.itemProvider else{parent.dismiss();return}
            let id=UUID(),parent=self.parent
            let work=Task{@MainActor in
                do {
                    let input=try await Self.read(provider)
                    let prepared=try await Self.encode(input)
                    try Task.checkCancellation()
                    parent.finish(id,.success(prepared))
                }catch{parent.finish(id,.failure(error))}
            }
            parent.start(id,{work.cancel()});parent.dismiss()
        }
        private static func boundedRead(_ url:URL)throws->Data {
            let values=try url.resourceValues(forKeys:[.fileSizeKey,.isRegularFileKey])
            guard values.isRegularFile==true,(1...MarketPreparedVideo.maxBytes).contains(values.fileSize ?? 0) else{throw MarketError("Escolha um vídeo de até 50 MB.")}
            let file=try FileHandle(forReadingFrom:url);defer{try? file.close()}
            // Read at most the configured limit + one even if the file changes after stat.
            var data=Data()
            while data.count<=MarketPreparedVideo.maxBytes {
                let chunk=try file.read(upToCount:min(1024*1024,MarketPreparedVideo.maxBytes+1-data.count)) ?? Data()
                if chunk.isEmpty{break};data.append(chunk)
            }
            guard (1...MarketPreparedVideo.maxBytes).contains(data.count) else{throw MarketError("Escolha um vídeo de até 50 MB.")}
            return data
        }
        private static func read(_ provider:NSItemProvider)async throws->Data {
            let box=MarketPhotoLoadBox()
            return try await withTaskCancellationHandler(operation:{
                try await withCheckedThrowingContinuation{continuation in
                    guard box.install(continuation) else{return}
                    let timeout=DispatchWorkItem{[weak box] in box?.finish(.failure(MarketError("O vídeo demorou para carregar.")),abort:true)}
                    DispatchQueue.global(qos:.utility).asyncAfter(deadline:.now()+40,execute:timeout)
                    let progress=provider.loadFileRepresentation(forTypeIdentifier:UTType.movie.identifier){url,_ in
                        let result=Result<Data,Error>{
                            guard let url else{throw MarketError("Não foi possível abrir o vídeo.")}
                            // The item-provider file exists only during this callback.
                            return try Self.boundedRead(url)
                        }
                        timeout.cancel();box.finish(result)
                    }
                    box.onAbort{timeout.cancel();progress.cancel()}
                }
            },onCancel:{box.finish(.failure(CancellationError()),abort:true)})
        }
        @MainActor private static func encode(_ input:Data)async throws->MarketPreparedVideo {
            try Task.checkCancellation()
            let folder=FileManager.default.temporaryDirectory.appendingPathComponent("hypou-video-"+UUID().uuidString,isDirectory:true)
            try FileManager.default.createDirectory(at:folder,withIntermediateDirectories:false,attributes:[.protectionKey:FileProtectionType.complete])
            defer{try? FileManager.default.removeItem(at:folder)}
            let source=folder.appendingPathComponent("source.mov"),destination=folder.appendingPathComponent("encoded.mp4")
            try input.write(to:source,options:[.atomic,.completeFileProtection])
            let asset=AVURLAsset(url:source)
            try await validate(asset)
            guard let session=AVAssetExportSession(asset:asset,presetName:AVAssetExportPresetMediumQuality),
                  session.supportedFileTypes.contains(.mp4) else{throw MarketError("Não foi possível converter o vídeo.")}
            session.outputURL=destination;session.outputFileType = .mp4;session.shouldOptimizeForNetworkUse=true
            session.fileLengthLimit=Int64(MarketPreparedVideo.maxBytes)
            let box=MarketPhotoLoadBox()
            let _:Data=try await withTaskCancellationHandler(operation:{
                try await withCheckedThrowingContinuation{continuation in
                    guard box.install(continuation) else{return}
                    let timeout=DispatchWorkItem{[weak box] in box?.finish(.failure(MarketError("A conversão do vídeo demorou demais.")),abort:true)}
                    DispatchQueue.global(qos:.utility).asyncAfter(deadline:.now()+90,execute:timeout)
                    session.exportAsynchronously{
                        timeout.cancel()
                        if session.status == .completed{box.finish(.success(Data()))}
                        else if session.status == .cancelled{box.finish(.failure(CancellationError()))}
                        else{box.finish(.failure(MarketError("Não foi possível converter o vídeo.")))}
                    }
                    box.onAbort{timeout.cancel();session.cancelExport()}
                }
            },onCancel:{box.finish(.failure(CancellationError()),abort:true)})
            try Task.checkCancellation()
            try await validate(AVURLAsset(url:destination))
            try Task.checkCancellation()
            return try MarketPreparedVideo(mp4:boundedRead(destination))
        }
        @MainActor private static func validate(_ asset:AVAsset)async throws{
            let duration=try await asset.load(.duration)
            let playable=try await asset.load(.isPlayable)
            let tracks=try await asset.loadTracks(withMediaType:.video)
            guard playable,duration.seconds.isFinite,duration.seconds>0,!tracks.isEmpty else{throw MarketError("O arquivo não contém um vídeo reproduzível.")}
            let generator=AVAssetImageGenerator(asset:asset);generator.appliesPreferredTrackTransform=true
            generator.maximumSize=CGSize(width:320,height:320)
            // Confirm an actual decodable frame, not just a filename/container declaration.
            let box=MarketPhotoLoadBox()
            let _:Data=try await withTaskCancellationHandler(operation:{
                try await withCheckedThrowingContinuation{continuation in
                    guard box.install(continuation) else{return}
                    let timeout=DispatchWorkItem{[weak box] in box?.finish(.failure(MarketError("O vídeo demorou para decodificar.")),abort:true)}
                    DispatchQueue.global(qos:.utility).asyncAfter(deadline:.now()+20,execute:timeout)
                    generator.generateCGImagesAsynchronously(forTimes:[NSValue(time:.zero)]){_,frame,_,result,_ in
                        timeout.cancel()
                        if result == .succeeded,let frame,frame.width>0,frame.height>0{box.finish(.success(Data()))}
                        else if result == .cancelled{box.finish(.failure(CancellationError()))}
                        else{box.finish(.failure(MarketError("Não foi possível decodificar o vídeo.")))}
                    }
                    box.onAbort{timeout.cancel();generator.cancelAllCGImageGeneration()}
                }
            },onCancel:{box.finish(.failure(CancellationError()),abort:true)})
        }
    }
}
#endif
