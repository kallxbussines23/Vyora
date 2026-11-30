import SwiftUI

private enum VyoraPalette {
    static let background = Color(red: 0.035, green: 0.03, blue: 0.055)
    static let surface = Color(red: 0.085, green: 0.07, blue: 0.12)
    static let accent = Color(red: 0.63, green: 0.43, blue: 0.98)
    static let secondary = Color.white.opacity(0.58)
}

private enum VyoraTab: String, CaseIterable {
    case home = "Beranda"
    case search = "Cari"
    case library = "Pustaka"

    var symbol: String {
        switch self {
        case .home: return "house"
        case .search: return "magnifyingglass"
        case .library: return "square.stack"
        }
    }
}

struct VyoraRootView: View {
    @State private var selectedTab: VyoraTab = .home

    var body: some View {
        ZStack {
            VyoraPalette.background.ignoresSafeArea()

            VStack(spacing: 0) {
                HStack {
                    Text("VYORA")
                        .font(.system(size: 25, weight: .black, design: .rounded))
                        .tracking(2.2)
                    Spacer()
                    Image(systemName: "waveform")
                        .font(.system(size: 19, weight: .bold))
                        .foregroundStyle(VyoraPalette.accent)
                }
                .padding(.horizontal, 22)
                .padding(.top, 12)
                .padding(.bottom, 22)

                Group {
                    switch selectedTab {
                    case .home:
                        placeholder(
                            title: "Temukan musik",
                            subtitle: "Jelajahi rilisan dan rekomendasi musik."
                        )
                    case .search:
                        placeholder(
                            title: "Cari musik",
                            subtitle: "Pencarian musik akan tersedia setelah integrasi katalog iOS."
                        )
                    case .library:
                        placeholder(
                            title: "Pustaka",
                            subtitle: "Playlist dan musik offline akan hadir pada tahap porting berikutnya."
                        )
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)

                HStack(spacing: 0) {
                    ForEach(VyoraTab.allCases, id: \.self) { tab in
                        Button {
                            selectedTab = tab
                        } label: {
                            VStack(spacing: 6) {
                                Image(systemName: tab.symbol)
                                    .font(.system(size: 18, weight: .semibold))
                                Text(tab.rawValue)
                                    .font(.system(size: 10, weight: .semibold))
                            }
                            .foregroundStyle(selectedTab == tab ? VyoraPalette.accent : VyoraPalette.secondary)
                            .frame(maxWidth: .infinity)
                            .padding(.vertical, 13)
                            .contentShape(Rectangle())
                        }
                        .buttonStyle(.plain)
                    }
                }
                .padding(.horizontal, 12)
                .background(VyoraPalette.surface)
            }
        }
    }

    private func placeholder(title: String, subtitle: String) -> some View {
        VStack(alignment: .leading, spacing: 12) {
            Text(title)
                .font(.system(size: 29, weight: .black))
                .foregroundStyle(.white)
            Text(subtitle)
                .font(.system(size: 14, weight: .medium))
                .foregroundStyle(VyoraPalette.secondary)
                .fixedSize(horizontal: false, vertical: true)
            Rectangle()
                .fill(VyoraPalette.accent.opacity(0.7))
                .frame(width: 42, height: 3)
                .padding(.top, 5)
        }
        .frame(maxWidth: .infinity, alignment: .leading)
        .padding(.horizontal, 24)
    }
}
