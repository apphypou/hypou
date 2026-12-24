#if os(iOS)
import Foundation
import Darwin
import HypouShared

/// Local-only storage, scoped by UUID owner. Never stored in Documents, Photos or iCloud.
final class MarketDeviceStore: NSObject, MarketAppleStoragePort {
    private let root:URL
    private static let gate=NSLock()
    override init() {
        root=FileManager.default.urls(for:.applicationSupportDirectory,in:.userDomainMask)[0].appendingPathComponent("hypou-market-v1",isDirectory:true)
        super.init()
    }
    private func fail(_ message:String)->NSError {NSError(domain:"Hypou.MarketStorage",code:1,userInfo:[NSLocalizedDescriptionKey:message])}
    private func uuid(_ value:String)throws->String {guard let u=UUID(uuidString:value),u.uuidString.lowercased()==value.lowercased() else{throw fail("Identificador inválido.")};return u.uuidString.lowercased()}
    private func validate(_ key:String)throws {guard (3...210).contains(key.utf8.count),(key=="w-pending" || key.hasPrefix("l-") || key.hasPrefix("o-")),key.utf8.allSatisfy({(48...57).contains($0)||(97...122).contains($0)||$0==45}) else{throw fail("Chave local inválida.")}}
    private func locked<T>(_ owner:String,_ action:(URL)throws->T)throws->T {
        Self.gate.lock();defer{Self.gate.unlock()}
        var dir=root.appendingPathComponent(try uuid(owner),isDirectory:true)
        try FileManager.default.createDirectory(at:dir,withIntermediateDirectories:true,attributes:[.protectionKey:FileProtectionType.complete])
        var options=URLResourceValues();options.isExcludedFromBackup=true;try dir.setResourceValues(options)
        try FileManager.default.setAttributes([.protectionKey:FileProtectionType.complete],ofItemAtPath:dir.path)
        let fd=Darwin.open(dir.appendingPathComponent("lock").path,O_CREAT|O_RDWR,0o600)
        guard fd >= 0 else {throw fail("Armazenamento privado indisponível.")};defer{_ = Darwin.close(fd)}
        guard flock(fd,LOCK_EX)==0 else {throw fail("Armazenamento ocupado.")};defer{_ = flock(fd,LOCK_UN)}
        return try action(dir)
    }
    private func data(_ file:URL)throws->Data? {
        do{return try Data(contentsOf:file)}catch let e as NSError where e.domain==NSCocoaErrorDomain && e.code==NSFileReadNoSuchFileError{return nil}
    }
    func read(owner:String,key:String)throws->String? {try validate(key);return try locked(owner){ dir in
        guard let bytes=try data(dir.appendingPathComponent(key+".r")) else{return nil}
        guard let text=String(data:bytes,encoding:.utf8) else{throw fail("Registro inválido.")};return text
    }}
    func keys(owner:String)throws->[String] {try locked(owner){dir in try FileManager.default.contentsOfDirectory(atPath:dir.path).filter{$0.hasSuffix(".r")}.map{let key=String($0.dropLast(2));try validate(key);return key}}}
    func replace(owner:String,key:String,expected:String?,next:String?)throws->Bool {
        try validate(key);guard (next?.utf16.count ?? 0)<=48000 else{throw fail("Registro muito grande.")}
        return try locked(owner){dir in let f=dir.appendingPathComponent(key+".r");let old=try data(f)
            guard old==expected.map({Data($0.utf8)}) else{return false}
            if let next {try Data(next.utf8).write(to:f,options:[.atomic,.completeFileProtection])}else if old != nil {try FileManager.default.removeItem(at:f)}
            return true
        }
    }
    func stage(owner:String,id:String,jpeg:KotlinByteArray)throws {
        guard jpeg.size>0 && jpeg.size<=10485760 else {throw fail("Foto inválida.")}
        let bytes=Data((0..<Int(jpeg.size)).map{ UInt8(bitPattern:jpeg.get(index:Int32($0))) })
        try stageData(owner:owner,id:id,bytes:bytes)
    }
    func stageData(owner:String,id:String,bytes:Data,checkLease:()throws->Void={})throws {
        guard (1...10485760).contains(bytes.count) else {throw fail("Foto inválida.")}
        try checkLease()
        try locked(owner){dir in try checkLease();let f=dir.appendingPathComponent(try uuid(id)+".jpg")
            if let old=try data(f){guard old==bytes else{throw fail("A foto salva é diferente.")};return}
            try bytes.write(to:f,options:[.atomic,.completeFileProtection])
        }
    }
    func uploadBytes(owner:String,id:String)throws->Data? { try locked(owner){dir in try data(dir.appendingPathComponent(try uuid(id)+".jpg"))} }
    func size(owner:String,id:String)throws->Int32 { try locked(owner){ dir in
        let file=dir.appendingPathComponent(try uuid(id)+".jpg")
        guard FileManager.default.fileExists(atPath:file.path) else {return -1}
        let count=try file.resourceValues(forKeys:[.fileSizeKey]).fileSize ?? -1
        guard (1...10485760).contains(count) else{throw fail("Foto inválida.")};return Int32(count)
    }}
    func load(owner:String,id:String)throws->KotlinByteArray? {
        guard let bytes=try uploadBytes(owner:owner,id:id) else{return nil}
        guard (1...10485760).contains(bytes.count) else{throw fail("Foto inválida.")}
        let result=KotlinByteArray(size:Int32(bytes.count));for (i,b) in bytes.enumerated(){result.set(index:Int32(i),value:Int8(bitPattern:b))};return result
    }
    func remove(owner:String,id:String)throws {try locked(owner){dir in let f=dir.appendingPathComponent(try uuid(id)+".jpg")
        if FileManager.default.fileExists(atPath:f.path){try FileManager.default.removeItem(at:f)}
    }}
    func readResult(owner:String,key:String)->MarketAppleText {
        do{return MarketAppleText(ok:true,value:try read(owner:owner,key:key))}catch{return MarketAppleText(ok:false,value:nil)}
    }
    func keysResult(owner:String)->MarketAppleKeys {
        do{return MarketAppleKeys(ok:true,value:try keys(owner:owner))}catch{return MarketAppleKeys(ok:false,value:[])}
    }
    func replaceResult(owner:String,key:String,expected:String?,next:String?)->MarketAppleCAS {
        do{return MarketAppleCAS(ok:true,value:try replace(owner:owner,key:key,expected:expected,next:next))}catch{return MarketAppleCAS(ok:false,value:false)}
    }
    func stageResult(owner:String,id:String,jpeg:KotlinByteArray)->Bool {
        do{try stage(owner:owner,id:id,jpeg:jpeg);return true}catch{return false}
    }
    func loadResult(owner:String,id:String)->MarketAppleBytes {
        do{return MarketAppleBytes(ok:true,value:try load(owner:owner,id:id))}catch{return MarketAppleBytes(ok:false,value:nil)}
    }
    func sizeResult(owner:String,id:String)->MarketAppleSize {
        do{return MarketAppleSize(ok:true,value:try size(owner:owner,id:id))}catch{return MarketAppleSize(ok:false,value:-1)}
    }
    func removeResult(owner:String,id:String)->Bool {
        do{try remove(owner:owner,id:id);return true}catch{return false}
    }
}
#endif
