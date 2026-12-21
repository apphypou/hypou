// swift-tools-version: 6.2
import PackageDescription
let package = Package(
    name: "HypouLiveKitRooms", platforms: [.iOS(.v15)],
    products: [.library(name: "HypouLiveKitRooms", targets:["HypouLiveKitRooms"])],
    dependencies: [.package(name: "HypouComms", path:"../.."),
                   .package(url: "https://github.com/livekit/client-sdk-swift.git", exact:"2.21.0")],
    targets:[.target(name:"HypouLiveKitRooms", dependencies:[
        .product(name:"HypouComms", package:"HypouComms"),
        .product(name:"LiveKit", package:"client-sdk-swift")
    ])], swiftLanguageModes: [.v5])
