import Foundation

enum VyoraServiceError: LocalizedError {
    case invalidResponse
    case noPlayableStream
    case http(Int)

    var errorDescription: String? {
        switch self {
        case .invalidResponse: return "Respons server tidak valid."
        case .noPlayableStream: return "Sumber audio yang kompatibel tidak ditemukan."
        case .http(let code): return "Server merespons HTTP \(code)."
        }
    }
}

final class VyoraMusicService {
    static let shared = VyoraMusicService()
    private let session: URLSession
    private let base = URL(string: "https://music.youtube.com/")!
    private let clientVersion = "20.10.4"
    private let userAgent = "com.google.ios.youtube/20.10.4 (iPhone; CPU iPhone OS 18_0 like Mac OS X;)"

    private init() {
        let config = URLSessionConfiguration.default
        config.timeoutIntervalForRequest = 20
        config.timeoutIntervalForResource = 60
        session = URLSession(configuration: config)
    }

    func search(_ query: String) async throws -> [VyoraSong] {
        var request = URLRequest(url: base.appending(path: "youtubei/v1/search?prettyPrint=false"))
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("5", forHTTPHeaderField: "X-YouTube-Client-Name")
        request.setValue(clientVersion, forHTTPHeaderField: "X-YouTube-Client-Version")
        request.setValue("https://music.youtube.com", forHTTPHeaderField: "Origin")
        request.setValue("https://music.youtube.com/", forHTTPHeaderField: "Referer")
        request.httpBody = try JSONSerialization.data(withJSONObject: [
            "context": ["client": [
                "clientName": "IOS",
                "clientVersion": clientVersion,
                "hl": "id",
                "gl": "ID"
            ]],
            "query": query,
            "params": "EgWKAQIIAWoKEAMQBBAJEAoQBQ=="
        ])
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw VyoraServiceError.invalidResponse }
        guard (200...299).contains(http.statusCode) else { throw VyoraServiceError.http(http.statusCode) }
        let json = try JSONSerialization.jsonObject(with: data)
        var found: [VyoraSong] = []
        collectSongs(in: json, into: &found)
        var seen = Set<String>()
        return found.filter { seen.insert($0.id).inserted }
    }

    func resolveStream(for song: VyoraSong) async throws -> URL {
        let endpoint = URL(string: "https://youtubei.googleapis.com/youtubei/v1/player?prettyPrint=false")!
        var request = URLRequest(url: endpoint)
        request.httpMethod = "POST"
        request.setValue("application/json", forHTTPHeaderField: "Content-Type")
        request.setValue(userAgent, forHTTPHeaderField: "User-Agent")
        request.setValue("5", forHTTPHeaderField: "X-YouTube-Client-Name")
        request.setValue(clientVersion, forHTTPHeaderField: "X-YouTube-Client-Version")
        request.httpBody = try JSONSerialization.data(withJSONObject: [
            "context": ["client": [
                "clientName": "IOS",
                "clientVersion": clientVersion,
                "hl": "id",
                "gl": "ID"
            ]],
            "videoId": song.id,
            "contentCheckOk": true,
            "racyCheckOk": true
        ])
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw VyoraServiceError.invalidResponse }
        guard (200...299).contains(http.statusCode) else { throw VyoraServiceError.http(http.statusCode) }
        let root = try JSONSerialization.jsonObject(with: data) as? [String: Any]
        let streaming = root?["streamingData"] as? [String: Any]
        let formats = (streaming?["adaptiveFormats"] as? [[String: Any]] ?? [])
            .filter { ($0["mimeType"] as? String)?.hasPrefix("audio/") == true && ($0["url"] as? String) != nil }
            .sorted { ($0["bitrate"] as? Int ?? 0) > ($1["bitrate"] as? Int ?? 0) }
        guard let raw = formats.first?["url"] as? String, let url = URL(string: raw) else {
            throw VyoraServiceError.noPlayableStream
        }
        return url
    }

    func lyrics(for song: VyoraSong) async throws -> VyoraLyrics? {
        let key = lyricsCacheKey(song)
        if let cached = UserDefaults.standard.data(forKey: key),
           let item = try? JSONDecoder().decode(VyoraLyrics.self, from: cached) {
            return item
        }
        var components = URLComponents(string: "https://lrclib.net/api/get")!
        components.queryItems = [
            URLQueryItem(name: "track_name", value: song.title),
            URLQueryItem(name: "artist_name", value: song.artist),
            URLQueryItem(name: "album_name", value: song.album),
            URLQueryItem(name: "duration", value: String(max(1, song.durationMs / 1000)))
        ].filter { $0.value?.isEmpty == false }
        var request = URLRequest(url: components.url!)
        request.setValue("Vyora/1.0 (iOS music player)", forHTTPHeaderField: "User-Agent")
        let (data, response) = try await session.data(for: request)
        guard let http = response as? HTTPURLResponse else { throw VyoraServiceError.invalidResponse }
        if http.statusCode == 404 { return nil }
        guard (200...299).contains(http.statusCode) else { throw VyoraServiceError.http(http.statusCode) }
        let result = try JSONDecoder().decode(VyoraLyrics.self, from: data)
        UserDefaults.standard.set(data, forKey: key)
        return result
    }

    func download(_ song: VyoraSong) async throws -> URL {
        let streamURL = try await resolveStream(for: song)
        let (temporary, response) = try await session.download(from: streamURL)
        guard let http = response as? HTTPURLResponse, (200...299).contains(http.statusCode) else {
            throw VyoraServiceError.invalidResponse
        }
        let folder = try offlineFolder()
        let destination = folder.appending(path: safeFileName(song.id) + ".m4a")
        if FileManager.default.fileExists(atPath: destination.path) {
            try FileManager.default.removeItem(at: destination)
        }
        try FileManager.default.moveItem(at: temporary, to: destination)
        _ = try? await lyrics(for: song)
        return destination
    }

    func offlineFolder() throws -> URL {
        let documents = FileManager.default.urls(for: .documentDirectory, in: .userDomainMask)[0]
        let folder = documents.appending(path: "offline_music", directoryHint: .isDirectory)
        try FileManager.default.createDirectory(at: folder, withIntermediateDirectories: true)
        return folder
    }

    private func safeFileName(_ value: String) -> String {
        value.unicodeScalars.map { CharacterSet.alphanumerics.contains($0) ? String($0) : "_" }.joined()
    }

    private func lyricsCacheKey(_ song: VyoraSong) -> String {
        "vyora_lyrics_" + [song.id, song.title, song.artist, song.album ?? ""].joined(separator: "|")
    }

    private func collectSongs(in value: Any, into result: inout [VyoraSong]) {
        if let array = value as? [Any] {
            for item in array { collectSongs(in: item, into: &result) }
            return
        }
        guard let object = value as? [String: Any] else { return }
        if let videoId = object["videoId"] as? String,
           let titleObject = object["title"] as? [String: Any],
           let runs = titleObject["runs"] as? [[String: Any]],
           let title = runs.first?["text"] as? String {
            let subtitle = object["subtitle"] as? [String: Any]
            let subtitleRuns = subtitle?["runs"] as? [[String: Any]] ?? []
            let artist = (object["artists"] as? [[String: Any]])?.first?["name"] as? String
                ?? subtitleRuns.first?["text"] as? String ?? "Unknown artist"
            let album = (object["album"] as? [String: Any])?["name"] as? String
            let thumbnails = ((object["thumbnail"] as? [String: Any])?["thumbnails"] as? [[String: Any]]) ?? []
            let artwork = thumbnails.last?["url"] as? String ?? ""
            let durationText = (object["lengthText"] as? [String: Any])?["runs"] as? [[String: Any]]
            let duration = durationText?.first?["text"] as? String ?? ""
            result.append(VyoraSong(
                id: videoId,
                title: title,
                artist: artist,
                album: album,
                durationMs: parseDuration(duration),
                artworkURL: artwork
            ))
        }
        for child in object.values { collectSongs(in: child, into: &result) }
    }

    private func parseDuration(_ text: String) -> Int64 {
        let parts = text.split(separator: ":").compactMap { Int64($0) }
        guard !parts.isEmpty else { return 0 }
        return parts.reversed().enumerated().reduce(Int64(0)) { $0 + $1.element * Int64(pow(60.0, Double($1.offset))) } * 1000
    }
}
