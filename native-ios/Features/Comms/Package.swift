// swift-tools-version: 5.9
import PackageDescription
let package = Package(
    name: "HypouComms", platforms: [.iOS(.v15), .macOS(.v12)],
    products: [.library(name: "HypouComms", targets: ["HypouComms"])],
    dependencies: [.package(name: "HypouNative", path: "../..")],
    targets: [.target(name: "HypouComms", dependencies: [
        .product(name: "HypouCore", package: "HypouNative"),
        .product(name: "HypouDesign", package: "HypouNative")
    ]), .testTarget(name: "HypouCommsTests", dependencies: ["HypouComms"])]
)
