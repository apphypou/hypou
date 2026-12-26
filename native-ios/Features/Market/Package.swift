// swift-tools-version: 5.9
import PackageDescription
let package = Package(
    name: "HypouMarket", platforms: [.iOS(.v15), .macOS(.v12)],
    products: [.library(name: "HypouMarket", targets: ["HypouMarket"])],
    dependencies: [.package(path: "../..")],
    targets: [
        .target(name: "HypouMarket", dependencies: [.product(name: "HypouCore", package: "native-ios"), .product(name: "HypouDesign", package: "native-ios")]),
        .testTarget(name: "HypouMarketTests", dependencies: ["HypouMarket"])
    ]
)
