// swift-tools-version: 5.9
import PackageDescription

let package = Package(
    name: "HypouExplore", platforms: [.iOS(.v15)],
    products: [.library(name: "HypouExplore", targets: ["HypouExplore"])],
    dependencies: [.package(path: "../..")],
    targets: [
        .target(name: "HypouExplore", dependencies: [
            .product(name: "HypouCore", package: "native-ios"),
            .product(name: "HypouDesign", package: "native-ios")
        ]),
        .testTarget(name: "HypouExploreTests", dependencies: ["HypouExplore"])
    ]
)
