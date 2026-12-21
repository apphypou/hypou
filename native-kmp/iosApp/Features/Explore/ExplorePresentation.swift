import SwiftUI

/// Pure presentation, shared by the real KMP-driven screen and the disconnected QA host.
/// No transport, filtering, eligibility, seller lookup or currency calculation here.
struct ExploreListingLabel<Media: View>: View {
    let name: String
    let price: String
    let category: String
    let location: String
    let media: Media

    init(name: String, price: String, category: String, location: String, @ViewBuilder media: () -> Media) {
        self.name = name; self.price = price; self.category = category
        self.location = location; self.media = media()
    }

    var body: some View {
        VStack(alignment: .leading, spacing: 0) {
            media
                .frame(maxWidth: .infinity)
                .frame(height: 172)
                .background(Color(uiColor: .tertiarySystemFill))
                .clipped()
                .accessibilityHidden(true)
            VStack(alignment: .leading, spacing: 6) {
                Text(category).font(.subheadline.weight(.semibold)).foregroundStyle(.secondary)
                Text(name).font(.title3.weight(.bold)).fixedSize(horizontal: false, vertical: true)
                Text(price).font(.headline).monospacedDigit()
                if !location.isEmpty {
                    Label(location, systemImage: "mappin.and.ellipse")
                        .font(.subheadline).foregroundStyle(.secondary)
                }
            }
            .padding(14)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .contentShape(Rectangle())
        .accessibilityElement(children: .ignore)
        .accessibilityLabel([name, price, category, location].filter { !$0.isEmpty }.joined(separator: ", "))
        .accessibilityHint("Abre os detalhes deste anúncio.")
    }
}

struct ExploreNoPhoto: View {
    var body: some View {
        Label("Sem foto", systemImage: "photo").font(.subheadline)
            .foregroundStyle(.secondary).frame(maxWidth: .infinity, maxHeight: .infinity)
    }
}

/// Glass belongs to navigation chrome, not repeating content, to keep media and text legible.
struct ExploreFilterButton: View {
    @Environment(\.accessibilityReduceTransparency) private var reduceTransparency
    let action: () -> Void
    private var control: some View {
        Button(action: action) {
            Image(systemName: "slider.horizontal.3").frame(minWidth: 44, minHeight: 44)
        }.accessibilityLabel("Filtros").accessibilityIdentifier("explore.filters")
    }
    @ViewBuilder var body: some View {
        #if compiler(>=6.2)
        if #available(iOS 26.0, *), !reduceTransparency {
            control.buttonStyle(.glass)
        } else {
            fallback
        }
        #else
        fallback
        #endif
    }
    private var fallback: some View {
        control.buttonStyle(.plain).background(Color(uiColor: .secondarySystemBackground), in: Capsule())
    }
}
