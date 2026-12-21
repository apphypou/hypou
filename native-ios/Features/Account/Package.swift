// swift-tools-version: 5.9
import PackageDescription
let package = Package(name: "HypouAccount", platforms: [.iOS(.v15), .macOS(.v12)],
    products: [.library(name: "HypouAccount", targets: ["HypouAccount"])],
    dependencies: [.package(name: "native-ios", path: "../..")],
    targets: [.target(name: "HypouAccount", dependencies: [.product(name: "HypouCore", package: "native-ios"), .product(name: "HypouDesign", package: "native-ios")]),
              .testTarget(name: "HypouAccountTests", dependencies: ["HypouAccount"])])
