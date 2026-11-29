# VYORA

VYORA is an Android music discovery and playback app.

## Data and playback architecture

- **Metadata and discovery:** YouTube Music InnerTube supplies search, home feeds, artists, albums, playlists, artwork, and track metadata.
- **Audio URL extraction:** NewPipeExtractor is the primary resolver, using the progressive audio extraction approach adapted from AbleMusicPlayer. If it cannot resolve a playable progressive URL, VYORA falls back to its existing yt-dlp Android resolver.
- **Playback:** AndroidX Media3 ExoPlayer handles streaming, queue, background playback, and media notifications.
- **User interface:** VYORA keeps its own interface; the streaming integration does not import AbleMusicPlayer screens.

The resolver only hands direct progressive audio URLs to Media3. It does not treat HLS/DASH manifests as ordinary audio files.

## Build

Open **Actions → VYORA Android APK → Run workflow**. The workflow extracts the source archive, applies the NewPipeExtractor integration, and builds a debug APK. The artifact is named `VYORA-debug-apk-ablemusicplayer`.

The app package ID is `com.vyorasound.app`. The build uses Android SDK 36 and JDK 17.

## Licensing and service notes

NewPipeExtractor, AbleMusicPlayer, and the retained yt-dlp Android fallback are GPL-3.0 components or projects. See `THIRD_PARTY_NOTICES.md` and upstream license files before redistributing builds.

YouTube interfaces are undocumented and may change. Use the app only for content you are authorized to access and follow applicable service terms.
