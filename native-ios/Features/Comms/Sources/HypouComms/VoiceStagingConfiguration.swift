import Foundation

/// Pure configuration checker. The host must independently require DEBUG and an explicitly linked
/// SDK, and re-check its verified member and foreground state before any media operation.
public struct VoiceStagingConfiguration {
    public let host:String
    public var origin:String {"wss://"+host}
    public init?(stagingEnabled:Bool, voiceEnabled:Bool, sdkLinked:Bool, stagingHost:String, liveKitHost:String) {
        guard stagingEnabled,voiceEnabled,sdkLinked,
              stagingHost != liveKitHost, liveKitHost == liveKitHost.lowercased(),
              (3...253).contains(liveKitHost.utf8.count),liveKitHost.contains(".") else{return nil}
        let labels=liveKitHost.split(separator:".",omittingEmptySubsequences:false)
        let alpha=Set("abcdefghijklmnopqrstuvwxyz"),alnum=Set("abcdefghijklmnopqrstuvwxyz0123456789")
        guard labels.allSatisfy({label in
            guard (1...63).contains(label.utf8.count),let first=label.first,let last=label.last else{return false}
            return alnum.contains(first) && alnum.contains(last) && label.allSatisfy{alnum.contains($0) || $0=="-"}
        }),labels.last?.contains(where:{alpha.contains($0)}) == true else{return nil}
        host=liveKitHost
    }
}
