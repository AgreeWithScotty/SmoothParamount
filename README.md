# Smooth Paramount

## Current development build

Version **0.3.0-native-tv-private** replaces the web-rendered interface with native Android TV screens, remote focus, native grids and dialogs. There is no WebView or HTML/JavaScript/CSS screen payload. Native sign-in, account/catalog client and Media3/Widevine playback are preserved. A real signed 0.2-to-0.3 update and TV controls passed. The signed Android TV app reached configuration and activation-code creation with HTTP 200 and generated a real code; the test canceled without entering account credentials. **Completed account login and protected playback remain unverified.**

- [Android TV source and verification limits](source/android-tv/README.md)
- [Signed test APK](packages/android-tv/0.3.0/SmoothParamount-0.3.0-native-tv-private.apk)
- [Source archive and checksums](packages/android-tv/0.3.0/)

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
