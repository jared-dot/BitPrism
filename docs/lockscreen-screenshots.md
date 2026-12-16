# Lock-screen screenshot references

Run `bash gradlew :app:testDebugUnitTest --tests '*LockScreenPlayerLookTest'`.
Use JDK 21, Robolectric 4.14.1 native graphics (nativeruntime-dist-compat
1.0.16), SDK 34 and the fixture's 360 × 800 mdpi viewport. The test selects
one reference per layout by host before comparison and requires zero
different ARGB pixels. The original PNGs remain in use outside Linux x86-64.

## Why Linux has separate images

The [Prism 1.8.3.1 renderer](https://github.com/Yigder/Prism/blob/2329b627d85defc7b09b2a3ce58ce73c3a7ca523/app/src/main/java/com/prism/music/ui/lockscreen/LockScreenLayouts.kt)
and Prism Glass 3ac8fc75 produced identical pixels on Linux x86-64.

| Layout | Historical vs original PNG | Current vs original PNG | Current vs historical |
| --- | ---: | ---: | ---: |
| Cover | 79 | 79 | 0 |
| Quiet | 63 | 63 | 0 |
| Lyrics | 116 | 116 | 0 |
| Full | 75 | 75 | 0 |

All 333 differences were at edges, with unchanged alpha and maximum RGB
channel changes of 1–4 levels. The clock and label drawing, Outfit font,
font resolution, type scale and off-state compositing agree. Both renderers
share the same test dependencies. This isolates the discrepancy from the
layout changes, without identifying the original host or exact rasterizer
difference. A separate 202-pixel variation in Cover and Full came from
PrismApp loading the star preference before the icon cache initialized.
The test uses a plain Application and isolated theme classes for the
historical heart. Production still uses the user's icon preference.

## Reproducing the comparison

1. Compile the linked historical file separately against the app's debug
   classes with the project's Kotlin and Compose compiler versions. Add
   only an unused trailing `val look: LockPlayerLook? = null` after
   `upNext` in LockScreenContent for constructor compatibility.
2. Put that output first on the debug unit test runtime classpath. Verify
   LockScreenLayoutsKt loads there. Run the four off-layout JUnit methods
   with the app module as working directory. Save the off PNGs from
   `build/lockscreen/look/` separately, then repeat without the override.
3. Compare decoded pixels, dimensions and difference masks. Only the
   historical run supplies the Linux images. Never update a reference
   from the implementation under test. Recheck both runs on native
   runtime upgrades and review any new differences before accepting them.
