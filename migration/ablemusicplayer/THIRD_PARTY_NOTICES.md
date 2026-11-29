# Third-party notices

VYORA uses the following third-party components in its audio playback stack:

- **NewPipeExtractor** — GPL-3.0. Upstream project and license: https://github.com/TeamNewPipe/NewPipeExtractor
- **AbleMusicPlayer** — GPL-3.0. Its NewPipeExtractor-based playback approach informed the VYORA adapter: https://github.com/uditkarode/AbleMusicPlayer
- **yt-dlp Android** — GPL-3.0. Retained as a fallback when NewPipeExtractor cannot resolve a progressive audio stream.

VYORA keeps its own user interface. The adapter selects a direct progressive audio stream and hands its URL to AndroidX Media3.

This notice is informational and does not replace complete license texts or applicable source-distribution obligations. Review the upstream license files before redistributing builds.
