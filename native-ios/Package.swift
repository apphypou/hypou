// swift-tools-version: 5.9
import PackageDescription

let package = Package(name: "HypouNative", platforms: [.iOS(.v15), .macOS(.v12)], products: [
    .library(name: "HypouCore", targets: ["HypouCore"]),
    .library(name: "HypouDesign", targets: ["HypouDesign"])
], targets: [
    .target(name: "HypouCore"),
    .target(name: "HypouDesign", dependencies: ["HypouCore"]),
    .testTarget(name: "HypouCoreTests", dependencies: ["HypouCore"])
])
