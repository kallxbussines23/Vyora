import AVFoundation
import MediaPlayer
import SwiftUI

@MainActor
final class VyoraPlayer: ObservableObject {
    @Published private(set) var currentSong: VyoraSong?
    @Published private(set) var isPlaying = false
    @Published private(set) var isLoading = false
    @Published private(set) var position: Double = 0
    @Published private(set) var duration: Double = 0
    @Published var errorMessage: String?
    let player = AVPlayer()
    private var timeObserver: Any?

    init() {
        configureAudioSession()
        timeObserver = player.addPeriodicTimeObserver(
            forInterval: CMTime(seconds: 0.5, preferredTimescale: 600),
            queue: .main
        ) { [weak self] time in
            guard let self else { return }
            self.position = time.seconds.isFinite ? time.seconds : 0
            self.duration = self.player.currentItem?.duration.seconds.isFinite == true
                ? self.player.currentItem!.duration.seconds : 0
        }
        NotificationCenter.default.addObserver(
            self,
            selector: #selector(itemEnded),
            name: .AVPlayerItemDidPlayToEndTime,
            object: nil
        )
        configureRemoteCommands()
    }

    func play(_ song: VyoraSong) {
        currentSong = song
        isLoading = true
        errorMessage = nil
        Task {
            do {
                let url = try await VyoraMusicService.shared.resolveStream(for: song)
                let item = AVPlayerItem(url: url)
                player.replaceCurrentItem(with: item)
                player.play()
                isPlaying = true
                isLoading = false
                updateNowPlayingInfo()
            } catch {
                isLoading = false
                errorMessage = error.localizedDescription
            }
        }
    }

    func playOffline(_ song: VyoraSong, fileURL: URL) {
        currentSong = song
        player.replaceCurrentItem(with: AVPlayerItem(url: fileURL))
        player.play()
        isPlaying = true
        updateNowPlayingInfo()
    }

    func toggle() {
        if isPlaying { player.pause() } else { player.play() }
        isPlaying = !isPlaying
        updateNowPlayingInfo()
    }

    func seek(_ seconds: Double) {
        player.seek(to: CMTime(seconds: max(0, seconds), preferredTimescale: 600))
    }

    func stop() {
        player.pause()
        player.replaceCurrentItem(with: nil)
        currentSong = nil
        isPlaying = false
        MPNowPlayingInfoCenter.default().nowPlayingInfo = nil
    }

    private func configureAudioSession() {
        do {
            try AVAudioSession.sharedInstance().setCategory(.playback, mode: .default, options: [.allowAirPlay, .allowBluetoothA2DP])
            try AVAudioSession.sharedInstance().setActive(true)
        } catch { errorMessage = error.localizedDescription }
    }

    private func updateNowPlayingInfo() {
        guard let song = currentSong else { return }
        MPNowPlayingInfoCenter.default().nowPlayingInfo = [
            MPMediaItemPropertyTitle: song.title,
            MPMediaItemPropertyArtist: song.artist,
            MPMediaItemPropertyAlbumTitle: song.album ?? "",
            MPNowPlayingInfoPropertyElapsedPlaybackTime: position,
            MPMediaItemPropertyPlaybackDuration: duration,
            MPNowPlayingInfoPropertyPlaybackRate: isPlaying ? 1.0 : 0.0
        ]
        MPRemoteCommandCenter.shared().playCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.toggle() }
            return .success
        }
        MPRemoteCommandCenter.shared().pauseCommand.addTarget { [weak self] _ in
            Task { @MainActor in self?.toggle() }
            return .success
        }
    }

    private func configureRemoteCommands() {
        MPRemoteCommandCenter.shared().playCommand.isEnabled = true
        MPRemoteCommandCenter.shared().pauseCommand.isEnabled = true
        MPRemoteCommandCenter.shared().nextTrackCommand.isEnabled = false
        MPRemoteCommandCenter.shared().previousTrackCommand.isEnabled = false
    }

    @objc private func itemEnded() { isPlaying = false }

    deinit {
        if let timeObserver { player.removeTimeObserver(timeObserver) }
        NotificationCenter.default.removeObserver(self)
    }
}
