# Smooth Paramount — Android TV

Version **0.14.0-series** is the US Paramount+ client in Kotlin and Jetpack Compose for TV. It uses native Media3 playback and the ONN D-pad. No WebView, browser playback, or official-app handoff is used. Saved account-profile history remains visible through connection failures; session recovery and pending completion sync retry automatically. The series page now combines compact season tabs, actual episode stills/descriptions and recommendation posters; history and Keep Watching share the quieter episode-card style. See [the complete screen design map](../../docs/SCREEN_DESIGN.md).

Install the APK in [packages/android-tv/0.14.0](../../packages/android-tv/0.14.0/). The application ID remains `com.agreewithscotty.smoothparamount`. This build uses the original local private-preview signing key. The Cursor-built 0.4.2/0.4.3 debug certificate differs; those installations need a fresh install and sign-in. Later builds using the private-preview key can update this build in place.

Activation-code and email sign-in call Paramount+ directly. Account status must return an authenticated profile before login is accepted. The activation code is shown only on the TV; use paramountplus.com/androidtv on your own device. Passwords and activation codes are never saved. Cookies, the local per-profile saved list and viewing history use Android Keystore AES-GCM storage.

Home, TV, movie genres, series, seasons, episodes, collections, live listings, sports and search use provider responses. Movies and episodes open a native details panel with Play, Resume where available, and Save/Remove. Series pages include a save action. My List uses the native Android TV watchlist routes and active-profile user context. Add/remove applies locally immediately, persists an encrypted pending change and synchronizes in the background with authoritative read-back. Unconfirmed changes remain available for retry. Movie and series saves use typed IDs; removals use the provider watchlist UUID.

Widevine device provisioning uses the CDM-returned provisioning endpoint without account or media tokens. Content license requests remain restricted to the provider-returned license origin. No keys are extracted and no DRM/security-level setting is changed. Playback controls hide after inactivity, support audio/subtitle selection including subtitles off, stop and release when leaving the app, record progress periodically and offer retry after playback failure.

The APK, matching source ZIP and checksums are in the version folder. Earlier device records remain with their respective older packages.

Diagnostics are available under Settings. Logs contain stage names, outcomes and HTTP status, not account values or media URLs. Native account creation, password-recovery requests, profile creation/editing/deletion, subscription details and device lists use the published provider operations. Billing changes and the device-security email complete through the provider’s account flow on a phone or computer. TV account screens explain those steps. Mobile downloads and transactional purchases are outside this Android TV client.

Use the checked Gradle wrapper with SDK 37.2, Build Tools 37.0.0 and JAVA_HOME/ANDROID_HOME set. Build the signed installable app with `gradlew.bat :app:assembleRelease`. Debug builds use a separate `.debug` application ID so tests do not replace the signed-in app. Release uses private-signing when present, otherwise the local Android debug key. Keep private-signing, credentials, account UI captures and toolchains out of Git.

Source and signed test APK uploads are authorized to main and existing testing only. Preserve release, Pages and publication workflows. Service routes are documented in [SERVICE.md](../../docs/SERVICE.md); focus and screens in [SPEC.md](../../docs/SPEC.md).

## Physical ONN verification — December 6, 2026

Real TV activation returned activated and authenticated account status. A fresh process restored that account. One Mile: Chapter Two returned a playback session; Widevine keys loaded, a first frame rendered, and the position advanced from 13.396 to 39.887 seconds. Progress sync returned HTTP 200. Pause/play, actual audio/subtitle tracks, closing only the track panel with Back, saved In Progress and resumed licensed playback were checked. Back also exited the installed release to the launcher. This evidence covers the named movie and this device/account; see the package validation report for the exact scope.

## Native account and playback completion in 0.6.0

Native forms support account registration, password recovery, cloud account reconnection, profile creation/renaming/category changes and confirmed deletion. Sensitive fields are cleared on submission or cancellation. Account/profile GraphQL operations send only first-party provider session cookies to the first-party host. My List now uses the native TV API described below. The existing native activation path is retained.

The player starts preparation after the secure video surface attaches. At completion it offers Replay, Return, or the next actual available episode; automatic next-episode playback has a cancellable countdown. Settings control autoplay and default subtitles. Viewing history includes completed marks per profile, with confirmed local clearing. Native PIN forms handle provider-required profile/content restrictions. Connection failures keep cached browse content and provide retry actions.

## Physical ONN checks — December 9, 2026

The signed 0.5.0 update preserved the account. Account restoration survived rapid catalog cancellation. The first 40 live movie rows all included duration and 22 included an exact trailer ID. A returned trailer rendered its first frame without parent-title progress changes. Main playback loaded Widevine keys, rendered and advanced; Home checkpointed the position, released the MediaSession and returned to Resume choices. Save created the JSONL report in Downloads, and Share opened Android’s chooser without transferring it. Unit tests: 27 passed. ONN suite: 13 reported, with 11 executed and 2 opt-in provider cases skipped; the signed provider metadata/preview check also passed separately.

Paused Left/Right changed the position by 15 seconds while retaining pause state, but protected seeking/reopening failed with insufficient output protection. The ONN reported connected HDCP_NONE and maximum HDCP 2.3. Successful protected seeking is not verified on this HDMI connection. No DRM level, key or resolution bypass was applied. Cloud My List and actual profile PIN acceptance remain unverified; see the feature map.

## My List, grid and branding in 0.7.0

Native watchlist reads paginate; additions use movieContentId, showId or channelSlug, and removals resolve the server UUID through the typed exists route. Encrypted local snapshots and pending changes are scoped to the active profile. No website-library session is required. The compact responsive grid shows five columns and three complete rows on the ONN standard layout, with direct row/column navigation and a small selected-title strip. Individualized serif launcher artwork uses a blue mountain, stars and plus; masters and generation prompts are in [artwork](artwork/README.md). This update was assembled as a signed APK; no new account/playback verification is claimed.

## Back navigation in 0.7.1

Back from a category, series, season or guide pops its actual parent even when the top menu has focus. In-memory destination snapshots restore the loaded items, pagination, selection, status, query and viewport immediately. Request generations prevent late network results from replacing a restored page. Root content returns focus to the top menu, a non-Home root returns to Home, and Home exits without a double-Back gate. Optional profile/sign-in screens return to their callers; PIN/forms cancel local work; nested delete confirmation returns to the editor. The keyboard dismisses before screen navigation. See the [screen-by-screen map and documentation sources](../../docs/BACK_NAVIGATION.md).

## Remote navigation and episode viewing in 0.8.0

All D-pad repeats move one step, the menu scrolls to every section, the final grid row stays put on Down, and vertical title actions no longer treat Left as Back. Focus borders and scrolling cover native choices and long track lists. The keyboard owns text navigation while visible. Standard media controls also work inside the track picker, and held seeking accelerates while preserving pause state.

Next-episode resolution validates actual series/season membership, walks returned pages and carries the new season context into playback. Every episode gets fresh player state and a unique MediaSession. Autoplay uses a cancellable countdown and explicit retry/end-of-series states. Episode/movie cards show watched/current progress, percentage and time left; series cards show the current or last-watched episode. Per-profile completion survives later pause/stop callbacks, and rewatches retain the previous watched mark. Visible cards refresh provider position in batches. Unknown history/duration is not invented. See [the full behavior and documentation map](../../docs/REMOTE_AND_EPISODES.md).

## Paramount account viewing in 0.9.0

Native account and per-series history import hasWatched, positions, timestamps and content metadata; native Keep Watching supplies the current and next episode for the active profile. These synchronize at startup/profile restore, app resume, on series/history screens and through Refresh Paramount+ history. Imported data is retained separately from local checkpoints in the encrypted per-profile shelf. Local-history clearing preserves account imports.

Next-episode selection now uses Paramount’s continuous-play nextEpisode.json response rather than inferred episode order. The supplied endCreditsChapterTime reveals Next episode and Watch credits before playback ends. There is no guessed near-end fallback or custom 15-second completion countdown; enabled Autoplay starts the returned episode when playback ends. See [the native contracts and behavior](../../docs/ACCOUNT_VIEWING.md).

## Television design — 0.10.0

Selected artwork now fills the upper browse backdrop with directional gradients for legibility. A native mountain/wordmark heads the navigation. Categories use full-bleed artwork with overlaid labels; programs retain title captions, saved marks and real viewing progress. The grid uses four to six columns with at least three visible rows in the standard layout. The focus treatment combines a light outline, a small scale/elevation change and a contrasting caption. Sign-in, activation, profile/PIN forms, settings, details and player controls share the same navy, blue and white surfaces. Details use a wide backdrop and a separate action panel. The original individualized launcher artwork is retained.

See [TV_DESIGN.md](../../docs/TV_DESIGN.md). UI changes do not establish account-sync or protected-playback success.

## Discovery and watch-state correction — 0.11.0

The previous category grid is replaced on Home by a featured actual program and horizontal provider-backed content rows. The left navigation drawer uses Up/Down and Right/OK to enter content. Poster rows use Left/Right; Down/Up changes rows or returns to the featured action. Per-row selection and horizontal viewport, vertical viewport and nested parent state are retained. Title actions run horizontally with Left/Right. Other forms and player controls keep their vertical order.

Native hasWatched history and hasFinishedCurrentEpisode in Keep Watching describe different facts and are now handled separately. Unfinished replays keep their prior watched history. Explicit newer unwatched flags can replace stale marks. Zero or full-duration scalar resume values do not establish completion; unknown status is visible as unavailable. Visible episodes also refresh per-series account history. Redacted viewing_labels outcomes count the displayed states without listing titles/account identifiers.

## Completion upload — 0.11.1

A genuine Media3 playback-ended event uses the total duration observed before the player tears down. Completed saves require a successful write and a provider watched/finished flag; a nearby resume position cannot confirm completion. Confirmed writes refresh native account history. Unconfirmed local completions remain pending and retry on the next launch. Profile changes cancel queued writes. See [COMPLETION_SYNC.md](../../docs/COMPLETION_SYNC.md). Kodi-only viewing recovery requires the actual Kodi watched database; no past SlyGuy recovery is claimed by this build.

## Compact player and season-first navigation — 0.12.0

The full-width vertical player panel and persistent progress-sync banner are removed. Transport uses compact play/pause, 10-second rewind/forward, native next-episode and caption icons with a slim timeline. Controls hide after four seconds, including when paused. Up/Down reveals controls, the timeline and icon row have spatial D-pad navigation, and Back dismisses the active picker/prompt/controls before returning to the caller. Audio/subtitle selection is an explicit narrow panel. Genuine playback failures still offer Retry/Back.

The provider's endCreditsChapterTime reveals a small lower-right Next episode/Watch credits card. Dismissing it keeps credits full screen. Autoplay still uses the actual provider next episode at completion; no arbitrary countdown is introduced. Sync saves/retries/diagnostics continue in the background, with pending status in Settings.

A short show selection now opens seasons from all entry points. Seasons precede About and Save in fresh and cached lists; season > episodes > episode details > playback is the normal flow. Branded blue actions are shared across Home, season and details/authentication screens. See [PLAYER_CONTROLS.md](../../docs/PLAYER_CONTROLS.md). A debug-only silent layout preview exercises the actual chrome composables without accounts or media; it is not included in the release APK and establishes no playback/account success.
