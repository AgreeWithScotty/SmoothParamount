# Smooth Paramount

## Current development build

Version **0.12.1-watched** is the native US Paramount+ app for Android TV: Kotlin/Compose screens, remote navigation, retained account sessions, provider browsing and Media3/Widevine playback. Home now opens real provider collections as horizontal program/poster rows beneath a featured title, with a collapsible left navigation drawer. Shows open their seasons first, then episodes and episode details. Playback uses compact icon controls, a slim timeline and a small provider-timed next-episode card. Background sync notices stay in Settings/Diagnostics. Home, season and detail actions share branded blue focus styling. See [player controls](docs/PLAYER_CONTROLS.md). Full-screen title pages use horizontal actions. Watched, replay, in-progress and unavailable status are distinct; a zero resume position does not establish unwatched status. Account progress at the provider’s full runtime now establishes completion, even when a separate watched flag lags. Completed viewing is retained independently of current resume position. Actual playback completion now reports the cached full duration and requires an explicit provider completion flag or read-back at the provider’s actual full runtime for confirmation; unconfirmed local completions retry on the next launch. This does not recover a separate Kodi database by itself. See [completion reporting and Kodi recovery](docs/COMPLETION_SYNC.md). See [the television design](docs/TV_DESIGN.md). It imports watched history and current episodes from the active Paramount+ account profile, including playback on other devices. Next-episode choice and the pre-end Next episode button use Paramount’s own nextVideo and endCreditsChapterTime data. See [account viewing and continuation](docs/ACCOUNT_VIEWING.md), the [remote map](docs/REMOTE_AND_EPISODES.md) and [Back navigation](docs/BACK_NAVIGATION.md). See the [feature map](docs/FEATURE_PARITY.md) and [service implementation](docs/SERVICE.md). Saved account-profile history remains visible through connection failures; session recovery and pending completion sync retry automatically.

- [Android TV source and verification limits](source/android-tv/README.md)
- [Signed test APK](packages/android-tv/0.12.1/SmoothParamount-0.12.1-watched.apk)
- [APK and checksums](packages/android-tv/0.12.1/)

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
