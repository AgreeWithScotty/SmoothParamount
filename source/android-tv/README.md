# Smooth Paramount — Android TV

Version **0.4.2-magazine-tv-private** is the US Paramount+ account client in Kotlin and Jetpack Compose for TV, with Media3/Widevine playback. Screens, focus, and the onn remote are specified in `/docs/SPEC.md`. The service routes are in `/docs/SERVICE.md`. The APK has no WebView. Watch actions stay in the Media3 player.

## Install

Install `../../packages/android-tv/0.4.2/SmoothParamount-0.4.2-magazine-tv-private.apk` on Android TV / Google TV, Android 8 or later. App label: **Smooth Paramount**. Repository application ID: `com.agreewithscotty.smoothparamount`. The historical browsing prototype used a different ID. The 0.4.2 test APK is signed with the debug keystore when the private preview key is not on the build machine, so it will not replace an install signed with the 0.3.0 private key.

Use your own subscription. Enter credentials only in the TV app, or use the app’s real activation code at `paramountplus.com/androidtv`. Never post passwords or codes in chat/reports.

## Implemented

- Native TV activation-code creation, bounded polling, expiry and cancellation; native email/password sign-in as an explicit alternative.
- Authenticated account-status verification, provider account profiles and profile switching. Anonymous configuration or code creation does not establish account login.
- Android Keystore AES-GCM session storage, fresh account verification on restoration, rotating cookies and explicit sign-out. Passwords are not saved.
- Actual Home collections, show groups, movies/search, provider season/episode sections, movie pagination and regional live listings. Unknown response structures fail explicitly.
- Selected-content playback-session requests and native Media3 HLS/DASH/Widevine. Manifest, license and session values must come from that response; there are no guessed stream URLs, source/title substitutions, key extraction or security-level changes.
- Actual track controls, pause/seek, license acceptance, first-frame and playing/advancement diagnostics. A prepared player is not proof of successful playback.
- Resume reads the selected programme’s actual service position. Local history records only real player advancement; progress synchronization has a separately reported outcome.
- Encrypted local My List scoped to authenticated profiles. Paramount+ My List synchronization is not claimed.
- Complete native report viewer, clipboard copy and document export. Redacted request routes/status/redirects/timings, parser structure, safe server errors and exception locations are recorded.

Recovery, billing, subscription/device administration and profile creation remain on official provider pages. The app does not invent undocumented account-management operations. Downloads and transactional checkout are not implemented.

## Verification limitation

**Authenticated login and protected playback are not verified.** The activation screen reaches a real code (HTTP 200) and is canceled without saving it. Catalog lists that do not need an account were loaded from Paramount+ on an API 34 TV emulator: home rows, show groups, a full movie genre, seasons, episodes, live channels, a channel’s listings, sports, collections, and search. Compose UI tests drive the D-pad through every screen with a fake catalog. Do not treat that fake catalog, or a prepared player, as account or playback proof.

The 0.1.0 and 0.2.0 reports are historical; the current native-only UI has separate signed APK/upgrade/remote verification. See `design/SCREEN_COVERAGE.md` for remaining coverage. Only an actual authenticated account response and granted DRM/decoded-frame/playing evidence can establish service success.

## Security and diagnostics

The interface is implemented in native Android widgets. No web renderer, JavaScript bridge, browser app or hosted website is used. Credentials, codes, account cookies and playback URLs stay in native code. Session/bookmarks/history are encrypted. Artwork gets no account cookies. Media authorization is limited to the returned origin; license redirects to another origin fail. Normal TLS validation remains enabled.

Reports omit passwords, codes, token/cookie values, query values, email and account/profile IDs. Media paths are redacted. Explicit success/cancel/failure and logging failures are recorded. Open **Help & diagnostics** before sign-in or **Settings** afterward. The emulator previously canceled document export; report viewing and clipboard copy are independent available paths. A canceled export is not a file-transfer success.

## Build

Gradle wrapper 9.9.3 is pinned to the maintainer SHA-256. Verified components: AGP 9.5.3, SDK 37.2, Build Tools 37.0.0, Media3 1.11.1 and AndroidX Annotation 1.11.0. The local Windows build uses verified Temurin 27.0.1.1+4, with Java 17 source/bytecode compatibility. Maintainer evidence is under `evidence/`.

Set JAVA_HOME and ANDROID_HOME, accept the SDK licenses and run `gradlew.bat assembleDebug assembleRelease lintDebug lintRelease`. Without the local private signing material, release output is unsigned. The checked test APK uses the preserved private key. Preserve it privately for future in-place updates; never upload private-signing, account data, raw account UI captures or toolchains.

## GitHub policy

User authorized source and signed test APK uploads to `AgreeWithScotty/SmoothParamount` on **main and existing testing**, including while the repository is public. These upload rules are the only rules shared with the other Android apps. Their UI/product directives do not apply here.

No release-branch updates, public GitHub Releases, Pages changes, publication dispatches, PrimeScene release or ScottyWins changes are authorized. Preserve existing repository workflows/Pages. Existing build CI is a compatibility check and does not publish the app.

## Protocol provenance

The newest checked provider reference is SlyGuy 0.9.21 in its maintainer-owned GitHub mirror. The primary archive directory returned 404. Exact source/hash: `evidence/provider-reference.json`. This independently written Java client uses the public request/response contract; the reference is not installed into Kodi or bundled as a dependency. See `design/NATIVE_INTEGRATION.md`.
