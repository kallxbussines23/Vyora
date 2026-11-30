import Foundation

struct VyoraSong: Codable, Identifiable, Hashable {
    var id: String
    var title: String
    var artist: String
    var album: String?
    var durationMs: Int64
    var artworkURL: String
    var durationText: String {
        let total = max(0, Int(durationMs / 1000))
        return String(format: "%d:%02d", total / 60, total % 60)
    }
}

struct VyoraLyrics: Codable {
    let trackName: String?
    let artistName: String?
    let albumName: String?
    let duration: Double?
    let instrumental: Bool?
    let plainLyrics: String?
    let syncedLyrics: String?

    enum CodingKeys: String, CodingKey {
        case trackName, artistName, albumName, duration, instrumental, plainLyrics, syncedLyrics
    }
}

struct VyoraPlaylist: Codable, Identifiable {
    var id: String
    var name: String
    var songs: [VyoraSong]
}
