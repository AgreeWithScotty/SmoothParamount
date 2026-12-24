# Smooth Paramount

## Current development build

Version **0.14.0-series** is the native US Paramount+ app for Android TV, using Kotlin/Compose, remote navigation, retained account sessions and native Media3/Widevine playback.

Series pages now put the content first: compact season/extras tabs, landscape episode stills, descriptions and provider metadata, a recommendation poster row and small Play/My List/About actions. The repeated series-poster bug is fixed by retaining episode thumbnails separately from show artwork. History and Keep Watching use the same restrained episode-card style. See [the series redesign](docs/SERIES_DESIGN.md) and [screen design map](docs/SCREEN_DESIGN.md).

Remote selection remains visible and retained across tabs, episodes, recommendations, details and playback. The provider's actual next-episode response restores its real season/episode selection. See [remote navigation](docs/REMOTE_AND_EPISODES.md).

Watched history, current episodes and progress use the active Paramount+ profile. Full-runtime account progress is recognized as completion; completed marks survive refreshes and temporary connection failures. Next episode and credits prompts use the provider's actual returned metadata. See [account viewing](docs/ACCOUNT_VIEWING.md), [completion sync](docs/COMPLETION_SYNC.md), [player controls](docs/PLAYER_CONTROLS.md), [Back navigation](docs/BACK_NAVIGATION.md) and [feature coverage](docs/FEATURE_PARITY.md).

- [Android TV source and verification limits](source/android-tv/README.md)
- [Signed test APK](packages/android-tv/0.14.0/SmoothParamount-0.14.0-series.apk)
- [APK and checksums](packages/android-tv/0.14.0/)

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

The existing testing download address is the fixed testing-channel alias. Publication workflows are separate from source/build uploads. Commit the signed file as `packages/android-tv/<version>/*.apk` or `dist/SmoothParamount-<version>.apk` on `testing` or `release`.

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

The supplied checklist is mapped in [FEATURE_PARITY.md](docs/FEATURE_PARITY.md). The installable APK, matching source archive and checksums are in the current version folder. Account and playback screens are native Android TV screens.
