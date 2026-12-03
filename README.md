# Smooth Paramount

Android TV app for Smooth Paramount (SmoothParamount). The current build is a placeholder leanback launcher, application id `com.agreewithscotty.smoothparamount`. Playback is not included. When sign-in is added, it is only for the account holder's own Paramount+ account.

- [Android TV source](source/android-tv/README.md)

## Branches

- `main` = new builds
- `testing` = test channel
- `release` = public channel

Updates go `main` -> `testing` -> `release`, never straight to `release`.

## Downloads

- Test: https://github.com/AgreeWithScotty/SmoothParamount-/releases/download/testing/SmoothParamount-testing.apk
- Public: https://github.com/AgreeWithScotty/SmoothParamount-/releases/latest/download/SmoothParamount.apk

Pages: https://agreewithscotty.github.io/SmoothParamount-/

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
