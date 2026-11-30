import Foundation

@MainActor
final class VyoraLibrary: ObservableObject {
    @Published private(set) var likedSongs: [VyoraSong] = []
    @Published private(set) var playlists: [VyoraPlaylist] = []
    @Published private(set) var offlineSongs: [VyoraSong] = []

    private let defaults = UserDefaults.standard

    init() { reload() }

    func reload() {
        likedSongs = decode([VyoraSong].self, key: "vyora_liked_songs") ?? []
        playlists = decode([VyoraPlaylist].self, key: "vyora_playlists") ?? []
        offlineSongs = decode([VyoraSong].self, key: "vyora_offline_songs") ?? []
        offlineSongs = offlineSongs.filter { offlineURL(for: $0) != nil }
    }

    func toggleLike(_ song: VyoraSong) {
        if likedSongs.contains(where: { $0.id == song.id }) {
            likedSongs.removeAll { $0.id == song.id }
        } else { likedSongs.insert(song, at: 0) }
        save(likedSongs, key: "vyora_liked_songs")
    }

    func createPlaylist(_ name: String) {
        let clean = name.trimmingCharacters(in: .whitespacesAndNewlines)
        guard !clean.isEmpty else { return }
        playlists.append(VyoraPlaylist(id: UUID().uuidString, name: clean, songs: []))
        save(playlists, key: "vyora_playlists")
    }

    func add(_ song: VyoraSong, to playlistID: String) {
        guard let index = playlists.firstIndex(where: { $0.id == playlistID }) else { return }
        if !playlists[index].songs.contains(where: { $0.id == song.id }) {
            playlists[index].songs.append(song)
            save(playlists, key: "vyora_playlists")
        }
    }

    func registerOffline(_ song: VyoraSong) {
        if !offlineSongs.contains(where: { $0.id == song.id }) { offlineSongs.insert(song, at: 0) }
        save(offlineSongs, key: "vyora_offline_songs")
    }

    func offlineURL(for song: VyoraSong) -> URL? {
        guard let folder = try? VyoraMusicService.shared.offlineFolder() else { return nil }
        let safe = song.id.unicodeScalars.map { CharacterSet.alphanumerics.contains($0) ? String($0) : "_" }.joined()
        let url = folder.appending(path: safe + ".m4a")
        return FileManager.default.fileExists(atPath: url.path) ? url : nil
    }

    func deleteOffline(_ song: VyoraSong) {
        if let url = offlineURL(for: song) { try? FileManager.default.removeItem(at: url) }
        offlineSongs.removeAll { $0.id == song.id }
        save(offlineSongs, key: "vyora_offline_songs")
    }

    private func save<T: Encodable>(_ value: T, key: String) {
        if let data = try? JSONEncoder().encode(value) { defaults.set(data, forKey: key) }
    }

    private func decode<T: Decodable>(_ type: T.Type, key: String) -> T? {
        guard let data = defaults.data(forKey: key) else { return nil }
        return try? JSONDecoder().decode(type, from: data)
    }
}
