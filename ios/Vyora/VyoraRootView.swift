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
    @State private var query = ""
    @State private var results: [VyoraSong] = []
    @State private var isSearching = false
    @State private var errorText: String?
    @State private var selectedSong: VyoraSong?
    @State private var showPlayer = false
    @State private var showLyrics = false
    @State private var lyrics: VyoraLyrics?
    @State private var isDownloading = false
    @State private var showCreatePlaylist = false
    @State private var playlistName = ""
    @StateObject private var player = VyoraPlayer()
    @StateObject private var library = VyoraLibrary()

    var body: some View {
        ZStack {
            VyoraPalette.background.ignoresSafeArea()
            VStack(spacing: 0) {
                header
                Group {
                    switch selectedTab {
                    case .home: homeContent
                    case .search: searchContent
                    case .library: libraryContent
                    }
                }
                .frame(maxWidth: .infinity, maxHeight: .infinity)
                if player.currentSong != nil { miniPlayer }
                tabBar
            }
        }
        .preferredColorScheme(.dark)
        .sheet(isPresented: $showPlayer) { playerSheet }
        .sheet(isPresented: $showLyrics) { lyricsSheet }
        .alert("Buat playlist", isPresented: $showCreatePlaylist) {
            TextField("Nama playlist", text: $playlistName)
            Button("Batal", role: .cancel) { playlistName = "" }
            Button("Buat") {
                library.createPlaylist(playlistName)
                playlistName = ""
            }
        }
        .onChange(of: player.currentSong) { song in
            selectedSong = song
        }
    }

    private var header: some View {
        HStack {
            VStack(alignment: .leading, spacing: 3) {
                Text("VYORA")
                    .font(.system(size: 24, weight: .black, design: .rounded))
                    .tracking(2.2)
                Text("MUSIC, IN YOUR FLOW")
                    .font(.system(size: 8, weight: .bold))
                    .tracking(2.0)
                    .foregroundStyle(VyoraPalette.secondary)
            }
            Spacer()
            Image(systemName: "waveform")
                .font(.system(size: 20, weight: .bold))
                .foregroundStyle(VyoraPalette.accent)
        }
        .padding(.horizontal, 22)
        .padding(.top, 12)
        .padding(.bottom, 18)
    }

    private var homeContent: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                VStack(alignment: .leading, spacing: 8) {
                    Text("Temukan suara baru.")
                        .font(.system(size: 29, weight: .black))
                    Text("Cari lagu, artis, album, dan playlist favoritmu.")
                        .font(.system(size: 13, weight: .medium))
                        .foregroundStyle(VyoraPalette.secondary)
                    Button {
                        selectedTab = .search
                    } label: {
                        Label("Jelajahi musik", systemImage: "magnifyingglass")
                            .font(.system(size: 13, weight: .bold))
                            .padding(.horizontal, 16)
                            .padding(.vertical, 12)
                            .background(VyoraPalette.accent, in: Capsule())
                            .foregroundStyle(.white)
                    }
                    .padding(.top, 8)
                }
                .padding(20)
                .frame(maxWidth: .infinity, alignment: .leading)
                .background(
                    LinearGradient(colors: [VyoraPalette.surface, VyoraPalette.accent.opacity(0.24)], startPoint: .topLeading, endPoint: .bottomTrailing),
                    in: RoundedRectangle(cornerRadius: 22)
                )
                sectionTitle("Putar kembali", subtitle: "Lagu yang kamu sukai")
                if library.likedSongs.isEmpty {
                    emptyState("Belum ada lagu favorit", symbol: "heart")
                } else {
                    songList(library.likedSongs)
                }
                sectionTitle("Playlist kamu", subtitle: "Koleksi personal")
                ForEach(library.playlists) { playlist in
                    VStack(alignment: .leading, spacing: 8) {
                        Text(playlist.name).font(.system(size: 15, weight: .bold))
                        Text("\(playlist.songs.count) lagu").font(.system(size: 11)).foregroundStyle(VyoraPalette.secondary)
                        songList(playlist.songs)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 18)
        }
    }

    private var searchContent: some View {
        VStack(spacing: 14) {
            HStack(spacing: 10) {
                Image(systemName: "magnifyingglass").foregroundStyle(VyoraPalette.secondary)
                TextField("Cari lagu atau artis", text: $query)
                    .submitLabel(.search)
                    .onSubmit { Task { await performSearch() } }
                if !query.isEmpty {
                    Button { query = ""; results = [] } label: {
                        Image(systemName: "xmark.circle.fill").foregroundStyle(VyoraPalette.secondary)
                    }
                }
                Button { Task { await performSearch() } } label: {
                    Image(systemName: "arrow.right")
                        .font(.system(size: 14, weight: .bold))
                        .foregroundStyle(VyoraPalette.accent)
                }
            }
            .padding(.horizontal, 15)
            .padding(.vertical, 13)
            .background(VyoraPalette.surface, in: RoundedRectangle(cornerRadius: 14))
            .padding(.horizontal, 20)

            if isSearching {
                ProgressView().tint(VyoraPalette.accent).padding(.top, 24)
                Spacer()
            } else if let errorText {
                emptyState(errorText, symbol: "exclamationmark.triangle")
                Spacer()
            } else if results.isEmpty {
                emptyState("Cari musik dari katalog YouTube Music", symbol: "music.note")
                Spacer()
            } else {
                ScrollView { songList(results).padding(.horizontal, 20) }
            }
        }
    }

    private var libraryContent: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 18) {
                HStack {
                    sectionTitle("Pustaka", subtitle: "Koleksi musikmu")
                    Spacer()
                    Button { showCreatePlaylist = true } label: {
                        Image(systemName: "plus")
                            .font(.system(size: 15, weight: .bold))
                            .foregroundStyle(.white)
                            .padding(11)
                            .background(VyoraPalette.accent, in: Circle())
                    }
                }
                sectionTitle("Offline Music", subtitle: "Tersimpan di dalam aplikasi")
                if library.offlineSongs.isEmpty {
                    emptyState("Belum ada musik offline", symbol: "arrow.down.circle")
                } else {
                    ForEach(library.offlineSongs) { song in
                        songRow(song, offline: true)
                    }
                }
                sectionTitle("Lagu disukai", subtitle: "\(library.likedSongs.count) lagu")
                songList(library.likedSongs)
                sectionTitle("Playlist", subtitle: "\(library.playlists.count) koleksi")
                ForEach(library.playlists) { playlist in
                    VStack(alignment: .leading, spacing: 8) {
                        Text(playlist.name).font(.system(size: 15, weight: .bold))
                        songList(playlist.songs)
                    }
                }
            }
            .padding(.horizontal, 20)
            .padding(.bottom, 20)
        }
    }

    private var miniPlayer: some View {
        Button { showPlayer = true } label: {
            HStack(spacing: 12) {
                artwork(player.currentSong, size: 42)
                VStack(alignment: .leading, spacing: 3) {
                    Text(player.currentSong?.title ?? "").font(.system(size: 13, weight: .bold)).lineLimit(1)
                    Text(player.currentSong?.artist ?? "").font(.system(size: 11)).foregroundStyle(VyoraPalette.secondary).lineLimit(1)
                }
                Spacer()
                Button { player.toggle() } label: {
                    Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                        .font(.system(size: 18, weight: .bold))
                        .foregroundStyle(.white)
                        .frame(width: 42, height: 42)
                }
                .buttonStyle(.plain)
            }
            .padding(10)
            .background(VyoraPalette.surface)
            .clipShape(RoundedRectangle(cornerRadius: 14))
            .padding(.horizontal, 12)
            .padding(.bottom, 8)
        }
        .buttonStyle(.plain)
    }

    private var tabBar: some View {
        HStack(spacing: 0) {
            ForEach(VyoraTab.allCases, id: \.self) { tab in
                Button { selectedTab = tab } label: {
                    VStack(spacing: 5) {
                        Image(systemName: tab.symbol).font(.system(size: 18, weight: .semibold))
                        Text(tab.rawValue).font(.system(size: 10, weight: .semibold))
                    }
                    .foregroundStyle(selectedTab == tab ? VyoraPalette.accent : VyoraPalette.secondary)
                    .frame(maxWidth: .infinity)
                    .padding(.vertical, 12)
                    .contentShape(Rectangle())
                }
                .buttonStyle(.plain)
            }
        }
        .padding(.horizontal, 12)
        .background(VyoraPalette.surface)
    }

    private var playerSheet: some View {
        VStack(spacing: 22) {
            Capsule().fill(.white.opacity(0.25)).frame(width: 38, height: 4).padding(.top, 10)
            artwork(player.currentSong, size: 270)
            VStack(spacing: 6) {
                Text(player.currentSong?.title ?? "").font(.system(size: 22, weight: .black)).lineLimit(2)
                Text(player.currentSong?.artist ?? "").font(.system(size: 14, weight: .medium)).foregroundStyle(VyoraPalette.secondary)
            }
            Slider(value: Binding(get: { player.position }, set: { player.seek($0) }), in: 0...max(1, player.duration))
                .tint(VyoraPalette.accent)
            HStack {
                Button { showLyrics = true; Task { await loadLyrics() } } label: {
                    Label("Lirik", systemImage: "text.quote").font(.system(size: 13, weight: .bold))
                }
                Spacer()
                Button {
                    guard let song = player.currentSong else { return }
                    library.toggleLike(song)
                } label: {
                    Image(systemName: player.currentSong.map { library.likedSongs.contains($0) } == true ? "heart.fill" : "heart")
                        .font(.system(size: 20, weight: .bold))
                }
                Spacer()
                Button {
                    guard let song = player.currentSong else { return }
                    isDownloading = true
                    Task {
                        do {
                            _ = try await VyoraMusicService.shared.download(song)
                            library.registerOffline(song)
                        } catch { player.errorMessage = error.localizedDescription }
                        isDownloading = false
                    }
                } label: {
                    if isDownloading { ProgressView().tint(VyoraPalette.accent) }
                    else { Image(systemName: "arrow.down.to.line").font(.system(size: 20, weight: .bold)) }
                }
                .disabled(isDownloading)
            }
            HStack(spacing: 48) {
                Image(systemName: "shuffle").foregroundStyle(VyoraPalette.secondary)
                Button { player.toggle() } label: {
                    Image(systemName: player.isPlaying ? "pause.fill" : "play.fill")
                        .font(.system(size: 26, weight: .black))
                        .foregroundStyle(.black)
                        .frame(width: 66, height: 66)
                        .background(.white, in: Circle())
                }
                Image(systemName: "repeat").foregroundStyle(VyoraPalette.secondary)
            }
            if let error = player.errorMessage {
                Text(error).font(.system(size: 12)).foregroundStyle(.red).multilineTextAlignment(.center)
            }
            Spacer(minLength: 10)
        }
        .padding(.horizontal, 24)
        .frame(maxWidth: .infinity, maxHeight: .infinity)
        .background(VyoraPalette.background.ignoresSafeArea())
        .presentationDetents([.large])
    }

    private var lyricsSheet: some View {
        ScrollView {
            VStack(alignment: .leading, spacing: 16) {
                Text("LIRIK").font(.system(size: 11, weight: .black)).tracking(2).foregroundStyle(VyoraPalette.accent)
                Text(player.currentSong?.title ?? "").font(.system(size: 23, weight: .black))
                if let text = lyrics?.syncedLyrics ?? lyrics?.plainLyrics, !text.isEmpty {
                    Text(text).font(.system(size: 17, weight: .bold)).lineSpacing(9)
                } else {
                    Text("Lirik belum tersedia.").foregroundStyle(VyoraPalette.secondary)
                }
            }
            .frame(maxWidth: .infinity, alignment: .leading)
            .padding(24)
        }
        .background(VyoraPalette.background.ignoresSafeArea())
        .presentationDetents([.medium, .large])
    }

    private func songList(_ songs: [VyoraSong]) -> some View {
        LazyVStack(spacing: 10) {
            ForEach(songs) { song in songRow(song) }
        }
    }

    private func songRow(_ song: VyoraSong, offline: Bool = false) -> some View {
        HStack(spacing: 11) {
            artwork(song, size: 48)
            VStack(alignment: .leading, spacing: 4) {
                Text(song.title).font(.system(size: 13, weight: .bold)).lineLimit(1)
                Text(song.artist).font(.system(size: 11)).foregroundStyle(VyoraPalette.secondary).lineLimit(1)
            }
            Spacer(minLength: 4)
            Button {
                if offline, let url = library.offlineURL(for: song) { player.playOffline(song, fileURL: url) }
                else { player.play(song) }
                showPlayer = true
            } label: {
                Image(systemName: "play.fill").font(.system(size: 13, weight: .bold)).foregroundStyle(VyoraPalette.accent).padding(10)
            }
            .buttonStyle(.plain)
            if offline {
                Button { library.deleteOffline(song) } label: {
                    Image(systemName: "trash").font(.system(size: 12)).foregroundStyle(VyoraPalette.secondary)
                }
                .buttonStyle(.plain)
            }
        }
        .padding(9)
        .background(VyoraPalette.surface.opacity(0.72), in: RoundedRectangle(cornerRadius: 13))
    }

    private func artwork(_ song: VyoraSong?, size: CGFloat) -> some View {
        AsyncImage(url: URL(string: song?.artworkURL ?? "")) { phase in
            if let image = phase.image { image.resizable().scaledToFill() }
            else { ZStack { VyoraPalette.surface; Image(systemName: "music.note").foregroundStyle(VyoraPalette.accent) } }
        }
        .frame(width: size, height: size)
        .clipShape(RoundedRectangle(cornerRadius: 10))
    }

    private func sectionTitle(_ title: String, subtitle: String) -> some View {
        VStack(alignment: .leading, spacing: 4) {
            Text(title).font(.system(size: 20, weight: .black))
            Text(subtitle).font(.system(size: 11, weight: .medium)).foregroundStyle(VyoraPalette.secondary)
        }
    }

    private func emptyState(_ text: String, symbol: String) -> some View {
        VStack(spacing: 9) {
            Image(systemName: symbol).font(.system(size: 25, weight: .medium)).foregroundStyle(VyoraPalette.accent)
            Text(text).font(.system(size: 13, weight: .medium)).foregroundStyle(VyoraPalette.secondary).multilineTextAlignment(.center)
        }
        .frame(maxWidth: .infinity)
        .padding(.vertical, 30)
    }

    private func performSearch() async {
        let clean = query.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        isSearching = true
        errorText = nil
        do { results = try await VyoraMusicService.shared.search(clean) }
        catch { errorText = error.localizedDescription; results = [] }
        isSearching = false
    }

    private func loadLyrics() async {
        guard let song = player.currentSong else { return }
        do { lyrics = try await VyoraMusicService.shared.lyrics(for: song) }
        catch { lyrics = nil }
    }
}
