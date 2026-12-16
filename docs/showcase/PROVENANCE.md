# BitPrism mobile showcase — provenance

## Basis

Repository: [jared-dot/BitPrism](https://github.com/jared-dot/BitPrism), branch `mobile-visual-refinement`. Verified accepted parent [`72a9eac3ad1654ea02380ec3395a87b1abf8f8fb`](https://github.com/jared-dot/BitPrism/commit/72a9eac3ad1654ea02380ec3395a87b1abf8f8fb), tree `58fe74943d62ebcfddcd50ef0708a13a75f18240`. The working source includes the combined header, playlist, branding and Now Playing changes in this update; it has not yet been compiled or published. The manifest's source_commit field identifies the verified parent, not a fabricated new commit.

The original 25 stills and 19 looping GIFs are reused, with affected screens refreshed. The mark is copied unchanged. All are original source-derived editorial illustrations, **not APK screenshots**. No private supplied recording, account picture or catalog art is distributed. The illustrations use fictional tracks, names and lyrics. Podcast replaces Radio in the tab bar with the same glyph; Top Picks now combines tracks, releases and playable artist stations, independently of Find Your Mood. The shared Home profile slot uses a fictional sample avatar in these visuals. The exact recommendation algorithm and artwork collage/station motion still differ from BitChord. The earlier white-backdrop correction is preserved; its physical device behavior is not certified here.

## Visual method

- Reproducible renderer: `render_showcase.py` (Python, Pillow, NumPy, CairoSVG; installed Inter Display fonts or DejaVu fallback, no font binaries included). It reconstructs a nominal 390 dp phone layout using current code, with synthetic demo content, artwork and original sample lyric lines. Device frames, status icons, artwork backgrounds, type metrics and some row compositions are editorial approximations rather than pixel-exact Compose output. Actual icons come from shipped `design/icons` SVGs and current `ReferenceBitChordIcons.kt` tab paths; some non-tab glyphs use the shipped Prism vector rather than the runtime reference override.
- `ReferencePageLayout.kt`: 16 dp gutter, 150 dp shelf cards, 12 dp radius and gap, 10 dp metadata gap, 26 dp section gap, 1.72 Explore aspect and 18 dp radius, 320 ms page push. `PrismChromeGeometry.kt`: 56 dp player, 58 dp expanded nav, 48 dp compact, 8 dp spacing. The staged fold study uses these dimensions and interpolation; it is not a Compose rendering trace. `PrismDropdownMenu.kt`: trigger-anchored menu, 30 dp radius, 112–280 dp width, 180/120 ms scale enter/exit, reduce-motion fallback. `MobilePageChrome.kt`: shared 42 dp Home profile action and secondary back/actions/title composition. `TopPicksScreen.kt` and `data/foryou/TopPicks.kt`: portrait 3:4, 280 dp maximum, bounded affinity-selected real content and one active artwork clip. Mood symbols are separate. Some demo descriptions are short synthetic sample copy.
- `PlayerChromeColor.kt`, `PlayerChromeTint.kt`, `PlayerControls.kt` and `PlayerLyrics.kt`: neutral geometry composited with additive lift and ColorDodge against the live, spatially aligned player backdrop. This replaces the earlier uniform palette-derived tint. The offline renderer applies the corresponding local-pixel blend to its original fictional mesh, not a capture of Android GPU output. Compact lyrics preserve 20 sp line height, 4 dp row padding, title-line slot +8 dp and 6 dp content offset above the scrubber. White mode and explicit scrubber preferences retain their existing treatment. Runtime visual parity, Canvas contrast and animated alignment require device verification.
- `BitPrismTransport.kt`: 180 ms play/pause morph; the settled play triangle is one closed outer contour (`PlayPauseGeometry.kt`), without a joined interior edge. `CoverFlight.kt`: 420 ms source flight duration; the promotional opening/closing study uses an editorial slide, not actual cover-flight output or proof that the reported white screen is fixed. Source timings are used in the illustrated portions; inter-frame quantization, hold lengths, phone entrance, theme transition, scroll and artwork motions are editorial. The compact chrome, search sequence and customization renderings are explanatory studies, not proof of exact motion parity. Animation is silent and contains no music playback or actual separated audio.
- The glass treatment is a clipped blur/veil study, not optical simulation of the native Haze shader or actual lens refraction. Explore fallback motifs show a supported no-art state; real provider results vary. Artist/Canvas previews use generated abstract artwork, never a third-party provider image or claim of service availability. Lyrics timing and neural diagrams are synthetic. AutoMix is explicitly experimental; no verified four-stem separation, audio quality, frame rate, battery claim, or actual model test. Sing availability depends on compatible models and devices.
- Original sample art, titles, names and lyrics are fictional; no private account data, credentials, listening history or third-party album covers. Historical `docs/screenshots` assets were not used because they are not established as current or cleared for this promotion. Supplied private references (including BitChord and defective transitions) were used for comparison only and are not distributed. No screenshot was captured. Android compilation, Android tests and signed APK assembly were not executed in this environment; standalone Kotlin logic and source checks were executed.
- Original illustrations and renderer are offered under repository GPL-3.0-or-later. Existing launcher artwork is copied unchanged from `images/prism-glass.png`; existing rights remain. Prism/BitChord reference glyphs retain upstream notices: see [reference attribution](../migration/REFERENCE-ATTRIBUTION.md), [BitChord license](../migration/BITCHORD-LICENSE.txt), and [repository license](../../LICENSE). Flutter Cupertino glyph outlines have the MIT provenance stated there. Inter and DejaVu were used as installed fonts; their binaries are not distributed. No Apple logos, fonts, stock phones or copyrighted catalog artwork are used.

## Reproduce the illustrations

With the verified source checkout and Python dependencies installed:

```sh
python -m pip install Pillow numpy cairosvg
python docs/showcase/render_showcase.py /path/to/BitPrism /path/to/output
```

The script generates media and a render index. Set `BITPRISM_RENDER_ONLY` to a comma-separated list of asset IDs to refresh only those files in an existing showcase. The brand mark is the unchanged file noted above; the SHA-256 manifest describes the delivered render. Font and library versions may change bytes when re-rendered. The supplied media are authoritative for this delivery.

GIFs encode infinite loop metadata, actual multiple frames and no click-to-play requirement. GitHub normally renders inline GIFs; browser accessibility/animation settings may suppress motion. Actual GitHub rendering is not verified until publication. Stills are available next to animations; see the alternatives below. Historical `hero.png`, `browse-motion.gif` and `browse-still.png` are retained unchanged but not linked from the new README. They are prior source-derived media, not current captures.

## Static alternatives

- [Hero entrance / motion composition](hero/hero-loop-01.gif) — [still](hero/hero-static-01.png)
- [Glass over scrolling content](glass/liquid-glass-loop-01.gif) — [still](glass/liquid-glass-static-01.png)
- [Menu opening and closing](glass/liquid-glass-loop-02.gif) — [still](glass/liquid-glass-static-02.png)
- [Glass appearance variations](glass/liquid-glass-loop-03.gif) — [still](glass/liquid-glass-static-01.png)
- [Full-width synchronized page push](navigation/navigation-loop-01.gif) — [still](navigation/navigation-static-01.png)
- [Navigation selection / transport chrome movement](navigation/navigation-loop-02.gif) — [still](navigation/navigation-static-02.png)
- [Player expansion and minimization](player/now-playing-loop-01.gif) — [still](player/now-playing-static-01.png)
- [Transport icon motion](player/now-playing-loop-02.gif) — [still](player/now-playing-static-02.png)
- [Moving artist artwork where supported](artwork/animated-artwork-loop-01.gif) — [still](artwork/animated-artwork-static-01.png)
- [Moving album / Canvas preview where supported](artwork/animated-artwork-loop-02.gif) — [still](artwork/animated-artwork-static-02.png)
- [Top Picks animated card behavior](discovery/discovery-loop-01.gif) — [still](discovery/discovery-static-01.png)
- [Mood browsing / discovery](discovery/discovery-loop-02.gif) — [still](discovery/discovery-static-02.png)
- [Explore to Search / result browsing](explore/explore-and-search-loop-01.gif) — [still](explore/explore-and-search-static-02.png)
- [Library to detailed collection](library/library-loop-01.gif) — [still](library/library-static-02.png)
- [Podcast discovery / continue listening](podcast/podcasts-loop-01.gif) — [still](podcast/podcasts-static-02.png)
- [Illustrative transition visualization, accurately qualified](audio/automix-loop-01.gif) — [still](audio/automix-static-01.png)
- [Synchronized lyrics / Sing controls](audio/sing-and-lyrics-loop-01.gif) — [still](audio/sing-and-lyrics-static-01.png)
- [Theme transition](appearance/appearance-loop-01.gif) — [still](appearance/appearance-static-02.png)
- [Customization controls / navigation order](appearance/appearance-loop-02.gif) — [still](appearance/appearance-static-03.png)

[Full asset manifest](ASSET-MANIFEST.tsv) gives the specific source paths, dimensions, frame counts, duration, size and SHA-256 for every promotional asset.
