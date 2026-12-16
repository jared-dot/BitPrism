<div align="center">

<img src="images/prism-glass.png" width="96" alt="BitPrism application icon" />

# BitPrism

**Music, beautifully reimagined.**

An independent, design-focused Android music player built on [Prism](https://github.com/Yigder/Prism).

[**Download for Android**](https://github.com/jared-dot/Prism-Glass/releases) · [Source](https://github.com/jared-dot/Prism-Glass) · [Issues](https://github.com/jared-dot/Prism-Glass/issues)

![Android 8+](https://img.shields.io/badge/Android-8%2B-242428?style=flat-square) ![License GPL](https://img.shields.io/badge/License-GPL--3.0%2B-242428?style=flat-square) ![Development](https://img.shields.io/badge/Development-Experimental-7654A8?style=flat-square)

<img src="docs/showcase/hero.png" width="960" alt="Source-derived BitPrism Home and Library phone illustrations" />

</div>

## Your music, through a different lens

Artwork leads the way. Floating glass controls, customizable browsing and full-width page transitions keep the focus on music, from your first discovery to the last track in a playlist.

<div align="center">
<img src="docs/showcase/browse-motion.gif" width="360" alt="Source-derived animation of featured discovery cards and synchronized horizontal page push" />

*Featured discovery motion and the 320 ms page-push layout, illustrated from source.*

[Static preview](docs/showcase/browse-still.png) · [Media provenance](docs/showcase/PROVENANCE.md)
</div>

## Explore. Listen. Make it yours.

| Experience | Built for your listening |
| --- | --- |
| **Liquid Glass** | Adaptive floating navigation, mini-player and contextual materials; Frosted Glass remains an alternative. |
| **Discovery** | Provider-backed Home recommendations, Top Picks, moods, Explore and Radio. |
| **Library** | Saved collections, subscriptions, listening history, downloaded and local music. |
| **Now Playing** | Artwork-led player, synchronized lyrics, Canvas where supported, queue and transport controls. |
| **Audio** | Existing crossfade, DJ, Sing, speed and pitch tools; optional experimental neural AutoMix source integration. |
| **Personal appearance** | Themes, icon choices, customizable tabs, glass controls and backups. |

The new neural and updater integrations are experimental until Android, actual-model and signed-APK validation are complete. The server-party panel is an experimental controller and explicit queue-copy client, not a verified live audio handoff implementation. No peer compatibility or performance claim is made before real-device testing.

## Install on Android

Download a published APK from [Releases](https://github.com/jared-dot/Prism-Glass/releases), then follow Android's installation confirmation. Android 8.0 or newer is required. Keep backups of important data. Updates over existing BitPrism installations must retain the same package (`com.jared.prismglass`) and compatible signing identity. Use a release with a higher version code; development build v1.0.7 remains unchanged by this source update.

The experimental in-app updater checks public releases and validates the APK before offering Android's installer. It does not silently install updates or use temporary build artifacts. Optional daily checks are off by default.

## Build and contribute

```sh
git clone https://github.com/jared-dot/Prism-Glass.git
cd Prism-Glass
git checkout mobile-visual-refinement
./gradlew :app:testDebugUnitTest :app:lintDebug --continue
```

Use the existing Android signing configuration for release publication. Never commit private signing keys, account data or credentials. Historical development records remain in [docs/build-history](docs/build-history/README.md). See [migration notes](docs/migration/REPOSITORY-MIGRATION.md) before any repository administration.

## Work in progress

BitPrism is a personal hobby project created through AI-assisted development and experimentation. Features depend on device, account, third-party services and build compatibility. There is no guaranteed update schedule, maintenance commitment or support promise. The images are source-derived illustrations with original sample artwork, not running APK screenshots or evidence of optical/performance validation.

## Credits & license

- [Yigder / Prism](https://github.com/Yigder/Prism) and its contributors: the application and core playback, library, lyrics and integrations.
- [Jared Alasa-as](https://github.com/jared-dot): BitPrism fork and visual direction.
- BitChord and its contributors: selected mobile reference icon geometry and layout inspiration; see [reference attribution](docs/migration/REFERENCE-ATTRIBUTION.md).
- [Haze](https://github.com/chrisbanes/haze) and Auris/Convx: optical rendering and folding layout reference.
- [Deezer Spleeter](https://github.com/deezer/spleeter), sherpa-onnx and ONNX Runtime: separation/model infrastructure.
- ChatGPT: AI-assisted design and coding.

BitPrism is distributed under GPL-3.0-or-later; see [LICENSE](LICENSE) and the original upstream notices. Apple Music is a visual inspiration only. This independent project is not affiliated with Apple, Google, YouTube, Spotify or other services. It is not an Apple Music client and does not provide Apple Music subscription access. Third-party media and trademarks remain the property of their respective owners; their use is subject to applicable law and service terms.
