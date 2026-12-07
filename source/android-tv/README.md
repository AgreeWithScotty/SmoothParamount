# Smooth Paramount — Android TV

Version **0.4.5-onn-tv-private** is the US Paramount+ client in Kotlin and Jetpack Compose for TV. It uses native Media3 playback and the ONN D-pad. No WebView, browser playback, or official-app handoff is used.

Install the APK in [packages/android-tv/0.4.5](../../packages/android-tv/0.4.5/). The application ID remains `com.agreewithscotty.smoothparamount`. This build uses the original local private-preview signing key. The Cursor-built 0.4.2/0.4.3 debug certificate differs; those installations need a fresh install and sign-in. Later builds using the private-preview key can update this build in place.

Activation-code and email sign-in call Paramount+ directly. Account status must return an authenticated profile before login is accepted. The activation code is shown only on the TV; use paramountplus.com/androidtv on your own device. Passwords and activation codes are never saved. Cookies, the local per-profile saved list and viewing history use Android Keystore AES-GCM storage.

Home, TV, movie genres, series, seasons, episodes, collections, live listings, sports and search use provider responses. Movies and episodes open a native details panel with Play, Resume where available, and Save/Remove. Series pages include a save action. My List and local viewing marks are device-local, not a claim of cloud watchlist sync.

Widevine device provisioning uses the CDM-returned provisioning endpoint without account or media tokens. Content license requests remain restricted to the provider-returned license origin. No keys are extracted and no DRM/security-level setting is changed. Playback controls hide after inactivity, support audio/subtitle selection including subtitles off, pause when leaving the app, record progress periodically and offer retry after playback failure.

Build and device evidence is in [validation.json](../../packages/android-tv/0.4.5/validation.json). Fake-catalog remote tests are UI evidence; the real provisioning check establishes only that the ONN can provision its CDM and open a session. Authenticated account status, accepted license, first frame and advancing playback are separate checks.

Diagnostics are available under Settings. Logs contain stage names, outcomes and HTTP status, not account values or media URLs. Account creation/recovery, billing, profile creation, device management, downloads and purchases are not implemented natively. No unsupported service operations are invented.

Use the checked Gradle wrapper with SDK 37.2, Build Tools 37.0.0 and JAVA_HOME/ANDROID_HOME set. Run `gradlew.bat assembleRelease assembleDebug assembleDebugAndroidTest :catalog:test lintRelease`. Debug builds use a separate `.debug` application ID so tests do not replace the signed-in app. Release uses private-signing when present, otherwise the local Android debug key. Keep private-signing, credentials, account UI captures and toolchains out of Git.

Source and signed test APK uploads are authorized to main and existing testing only. Preserve release, Pages and publication workflows. Service routes are documented in [SERVICE.md](../../docs/SERVICE.md); focus and screens in [SPEC.md](../../docs/SPEC.md).

## Physical ONN verification — December 6, 2026

Real TV activation returned activated and authenticated account status. A fresh process restored that account. One Mile: Chapter Two returned a playback session; Widevine keys loaded, a first frame rendered, and the position advanced from 13.396 to 39.887 seconds. Progress sync returned HTTP 200. Pause/play, actual audio/subtitle tracks, closing only the track panel with Back, saved In Progress and resumed licensed playback were checked. Back also exited the installed release to the launcher. This evidence covers the named movie and this device/account; see the package validation report for the exact scope.
