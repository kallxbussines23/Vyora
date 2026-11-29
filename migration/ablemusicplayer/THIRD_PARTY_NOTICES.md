# Third-party notices

VYORA uses **NewPipeExtractor** (GPL-3.0) for its primary audio-stream extraction adapter. The extraction approach is inspired by **AbleMusicPlayer** (GPL-3.0), while VYORA retains its own interface and Media3 playback pipeline.

- NewPipeExtractor: https://github.com/TeamNewPipe/NewPipeExtractor
- AbleMusicPlayer: https://github.com/uditkarode/AbleMusicPlayer

The existing InnerTube Player resolution path remains in VYORA as a fallback if NewPipeExtractor cannot produce a playable progressive stream.

This notice is informational and does not replace complete license texts or applicable source-distribution obligations. Review upstream license files before redistributing builds.
