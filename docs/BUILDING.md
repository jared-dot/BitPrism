# Building BitPrism for Android

This documentation is for the Android mobile application. The current application ID is `com.jared.prismglass`; `minSdk = 26` (Android 8.0), as defined in `app/build.gradle.kts`. Published releases: https://github.com/jared-dot/BitPrism/releases.

```sh
git clone https://github.com/jared-dot/BitPrism.git
cd BitPrism
git checkout mobile-visual-refinement
./gradlew :app:assembleDebug
```

For comprehensive validation, use the repository’s existing full workflow or run `./gradlew :app:testDebugUnitTest :app:lintDebug --continue` in an appropriately configured Android environment. For routine mobile changes, the existing Build Prism Glass APK workflow uses the focused class inventory in `.github/ci/mobile-targeted-tests.txt`, compiles Android and assembles a signed APK. Use its full mode for manual comprehensive or version-tag validation.

Use the existing signing configuration for release publication; never commit private signing keys, account data or credentials. APK updates require the same package, compatible signing identity and appropriate version code. Back up important data. The experimental updater checks public releases and validates APKs before offering Android's installer; it does not silently install updates. Optional daily checks are off by default in the inspected source. Neural integrations and the party controller remain experimental: no verified live audio handoff, model quality, peer compatibility or benchmark claim is made here.

See [development history](build-history/README.md), [migration notes](migration/REPOSITORY-MIGRATION.md), [reference attribution](migration/REFERENCE-ATTRIBUTION.md) and [license](../LICENSE). Retain all upstream notices and respect service terms.
