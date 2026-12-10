# Smooth Paramount

## Current development build

Version **0.5.0-tv-features-private** is a Kotlin Jetpack Compose for TV client: magazine spreads of Paramount+ artwork, D-pad focus, activation-code sign-in, and Media3/Widevine playback through Paramount+’s own session token. Catalog lists that do not need an account were read from the live service. Account activation, restoration and protected playback were verified on the physical ONN 4K Plus (Android 14). The current 0.5.0 check rendered video and verified background-stop cleanup, but seeking/reopening also encountered insufficient HDMI output protection. Cloud My List and actual PIN acceptance remain unverified. The exact checks and limits are in the package validation report. The service contract is in [docs/SERVICE.md](docs/SERVICE.md) and the screens are in [docs/SPEC.md](docs/SPEC.md).

- [Android TV source and verification limits](source/android-tv/README.md)
- [Signed test APK](packages/android-tv/0.5.0/SmoothParamount-0.5.0-tv-features-private.apk)
- [APK and checksums](packages/android-tv/0.5.0/)

Uploads are authorized for main and existing testing only. No release branch, public release, Pages change or publication workflow dispatch is included. Only these upload rules are shared with the other Android apps.

## Branches

- `main` = new builds
- `testing` = test channel
- `release` = public channel

Updates go `main` -> `testing` -> `release`, never straight to `release`.

## Downloads

- Test: https://github.com/AgreeWithScotty/SmoothParamount/releases/download/testing/SmoothParamount-testing.apk
- Public: https://github.com/AgreeWithScotty/SmoothParamount/releases/latest/download/SmoothParamount.apk

Pages: https://agreewithscotty.github.io/SmoothParamount/

These release URLs stay empty until **Update repository** publishes an APK. Commit the signed file as `packages/android-tv/<version>/*.apk` or `dist/SmoothParamount-<version>.apk` on `testing` or `release`.

## Install with Downloader

1. On the Android TV, install **Downloader** by AFTVnews from the Play Store if it is not already installed.
2. Open Downloader.
3. Enter the test URL or the public URL above and start the download.
4. When the APK finishes, install it. If Android asks, allow Downloader to install unknown apps, then install again.
5. Open **Smooth Paramount** from the app list.

## Actions

**Build APK** runs on pushes to `main` and `testing`, and manually. It succeeds with a notice when the branch has no Android project, or when `source/android-tv` has no Gradle wrapper yet.

**Update repository** runs manually from Actions (`workflow_dispatch` on `main`). It publishes the newest `packages/android-tv/<version>/*.apk` on `testing`, falling back to `dist/SmoothParamount-*.apk`, as the `testing` prerelease (`SmoothParamount-testing.apk`, not Latest). When `release` has an APK, it publishes `v<version>` as Latest, including `SmoothParamount.apk`.

## Requested feature checklist

The supplied Smooth Prime checklist is mapped in [FEATURE_PARITY.md](docs/FEATURE_PARITY.md). Cloud My List writes and real PIN verification remain unverified because the provider website account resolver does not accept the native TV session; local saves and normal Paramount playback remain separate.
