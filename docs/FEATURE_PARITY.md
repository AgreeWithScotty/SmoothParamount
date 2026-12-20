# Requested TV feature checklist — Smooth Paramount 0.9.0

The supplied Smooth Prime 0.1.21 list is the feature reference. Paramount retains its own branding, navigation sections and provider protocol. The table describes the native implementation and the provider-specific behavior.

| Requested behavior | Paramount implementation / boundary |
|---|---|
| Android TV launcher, remote interface, full-screen, keep awake | Native Compose TV launcher and `FLAG_KEEP_SCREEN_ON`; no web renderer. |
| Original fonts, artwork and styling | Provider title artwork/logos, a compact blue-accent grid and individualized Smooth Paramount+ serif launcher art with a mountain and stars. |
| Provider sign-in, retained session, startup account header, sign-out cleanup | Native Paramount TV activation or email sign-in, authenticated status verification, encrypted retained cookies/profile display name, and cache/session/shelf cleanup on sign-out. |
| Account area and profile picker, active/kids/PIN indicators | Account navigation at the right of the masthead; current-profile header; active, kids and PIN-required labels from provider profile fields. |
| Profile PIN entry | Native masked four-digit form and Paramount’s published `isValidParentalControlPIN` operation. Switching is blocked until a required PIN is accepted. The same first-party session transport supports the provider’s PIN validation; a required PIN cannot be bypassed. |
| Per-profile My List, progress and resume | Encrypted shelf keyed by the authenticated active profile; switching clears cached personalized screens and navigation/resume memory. |
| Movies, TV, In Progress, Extras/services, Watchlist, Search, Settings | Paramount has Home, TV, Movies, Collections, Live, Sports, My List, In Progress, Search, Settings and Account. Collections is the closest equivalent to provider extras; Amazon channel storefronts are not introduced. |
| Menu preloading and startup presentation | Home opens from cache when available; first pages of the remaining main menus preload in the background. No second sign-in/startup presentation is inserted during menu changes. |
| Genre browsing, independent menu positions, restored genre/title and Back paths | Per-section destination stacks preserve loaded rows, selected title, nested genre/series/season, pagination, query and viewport. Back restores the snapshot immediately and ignores late responses from abandoned destinations. See [BACK_NAVIGATION.md](BACK_NAVIGATION.md). |
| Show/season/episode navigation and season artwork | Provider show menus, season availability and episode pages; provider season/show assets are retained. |
| Distinct genre art and further catalog/episode pages | Existing concurrent artwork decoration and forward pagination; a failed additional page now has a retry action. |
| Provider search | Paramount content search with empty/no-results/error states. |
| Hold OK and saved-list options | A distinct held OK opens the selected title’s actions without opening the series or starting playback. |
| Add/remove and verified result | One Add/Remove from My List action writes and checks the encrypted per-profile shelf immediately. Native Android TV watchlist routes synchronize typed content IDs and server UUIDs, with read-back; failed changes remain queued and removals stay hidden locally until confirmed. |
| Selected-program hero, provider logos, small text fallback | A compact selected-title strip shows provider logos or text, with fitted art/preview beside it; the grid retains room for fifteen tiles on the ONN standard layout. |
| Black information column, narrow fade, fitted right-side art | Compact selected-title information, fitted thumbnail/preview and a responsive four-to-six-column grid; all art remains fitted. |
| Automatic previews with sound | After a short selection dwell, only a trailer ID or preview URL returned for that title is used; audio is enabled. No guessed or sibling-title preview is substituted. |
| Artwork until the first frame, and fallback when refused | Art remains under the player until the preview reports its first frame. Failure leaves the art visible. |
| Preview stop conditions and no progress pollution | Preview is disposed or stopped on navigation, details/dialogs, profile changes, backgrounding and main playback. The preview player never sends viewing checkpoints or progress beacons. |
| Native Media3, DASH/HLS, Widevine, audio/video/subtitles | Provider-returned manifest/license with native platform decoding and normal Widevine. Device decoder capabilities govern native track selection; no security-level downgrade or extracted keys. |
| Amazon measured-capability playback-resource requests | Amazon-specific request fields are not sent to Paramount. The Paramount session-token contract is retained, and the native player uses the TV’s decoder/track capabilities. |
| Amazon introductory Card + Main playlists | Amazon-specific. Paramount’s actual returned manifest is used; no artificial playlist concatenation is added. |
| Controls and timeline | Native elapsed/duration display and a playback timeline. |
| Center OK pause/play; 15-second Left/Right | Center on the transport toggles playback. Left/Right seek exactly 15 seconds, clamped at the ends; seeking does not call play/pause and preserves the current state. |
| Up/Down reveal controls, media buttons and media session | Controls reveal on Up/Down; Android MediaSession and dedicated media controls are connected to the native player. |
| Back stops playback; no upper-right Stop; stop on background | Back closes tracks first, then stops the main player and restores browsing. Controls are at the bottom; backgrounding stops main playback. |
| Local checkpoints on periodic/pause/play/seek/stop/completion | Real player events write the encrypted shelf, including duration and completion. Live streams and previews are excluded. |
| Positions survive closing and are scoped to profile/program | Stored in the encrypted session shelf under the exact selected provider content ID and active profile. |
| Read provider resume, Resume/Start over, initial Resume focus | Details checks the selected content’s provider position and combines it with the local position; pending local progress is retained over stale remote reads; otherwise the fresh provider position is used. Resume is first. Progress checking offers Retry on failure and does not silently start a program. |
| Cancel preserves the saved position | Checking/canceling details writes no playhead. A playback request can also be canceled before the player opens. |
| Upload progress and check after acknowledged final save | The known Paramount beacon runs on a serial background worker. The selected content’s streams endpoint is read afterward to check visibility; an unconfirmed save produces a notice. |
| Local position when cloud saving fails | Local persistence precedes cloud work and is retained on failure. The player shows the cloud-save notice. |
| Watched/Unwatched/In Progress, played/time-left, card bars | Cards show known Watched/Unwatched/In progress state, percentage, remaining time and a bar. Details/player show elapsed/total/remaining. Series identify the current or last-watched episode. Completion survives later pause/stop and rewatches retain their watched history. Unknown status is not treated as Unwatched. |
| Estimated time marked `~` | No estimated timing is fabricated. Labels use actual player/provider duration; time-left is omitted when duration is unknown. |
| Background visible-title progress refresh | Selected/visible playable IDs refresh with throttling; exact content ID and profile checks prevent mixing titles or profiles. |
| Trailer/sibling-episode protection | Preview plans cannot checkpoint; resume requests use the exact selected ID and reject a different returned ID. |
| Refresh after playback/final reporting | Local viewing state revises immediately on checkpoint; cloud confirmation updates the visible notice, and visible-title reads refresh the provider position. |
| Predictable Back and exit | Categories restore their actual parent regardless of menu focus. Root content focuses the top menu; non-Home roots return to Home, then Home exits without confirmation. This 0.7.1 behavior follows the user-requested Android TV guidance review and supersedes the earlier double-Back preference. Native Back dispatch handles a complete press. |
| Complete diagnostic report, Save/share, original filename | A retained JSONL journal in app-private storage, Settings access, Android document Save and share chooser, and `diagnostic-report.jsonl`. A canceled chooser is not reported as a successful transfer. |
| History retained through signed updates and diagnostic detail | App data is preserved by in-place signed updates. Records include timestamps/version, stages, attempts, HTTP/timing/redirect structure, parser shape, player events, explicit outcomes and exception locations. |
| Exclude private diagnostic values | No response bodies, passwords, PINs, codes, cookie/token values, private account IDs or media URLs are logged. Defensive filtering also redacts sensitive key/value pairs and URLs. |
| Signed upgrades, versioned APK/source/checksums, rollback | Original private-preview key and application ID retained; package folder includes APK, source ZIP, checksums and evidence. Older packages remain. |
| Main/testing only; no release/ScottyWins changes | Source and test packages are pushed only to existing main and testing. Release, Pages and publication workflows are untouched. |

## Account and completion flows in 0.6.0

Welcome includes native account creation and password recovery. Account adds profile creation/editing/deletion, subscription details, signed-in devices and cloud reconnection. Deletion, sign-out and local-history clearing require an explicit native confirmation. The provider’s billing and device-security email flows are explained on the TV for completion on a phone or computer.

As of 0.7.0, My List uses the native apps-api watchlist contract with the active profile user context. It does not depend on a website GraphQL library session. Other account/profile operations retain their first-party GraphQL transport. Published identity sign-in and registration operations are available in native forms, including their published legacy alternatives when the identity operation is unavailable.

The video surface is secured before decoder/DRM preparation. Normal Widevine and the provider’s output-protection policy are retained. Playback completion offers the next actual available episode, Replay and Return. Autoplay has a cancellable countdown and an independent setting. Episode numbering and provider-returned season availability determine the queue. Default subtitles and per-profile completed viewing history are included.

The prior package’s HDMI output-protection record remains historical evidence; the app presents an actionable HDMI error when the platform denies protected output. It does not change DRM security levels or evade that policy.

Provider contracts are recorded in the source implementation and `source/android-tv/evidence/feature-contracts-2026-12-16.json`.

## Remote and series updates in 0.8.0

See [REMOTE_AND_EPISODES.md](REMOTE_AND_EPISODES.md) for the complete current map. Next episode carries its actual season context, including when crossing into the next returned season. Player state is fresh for every playback generation. Autoplay retains a cancellable countdown; queue failures offer Retry and the final available episode has an explicit end state. All visible playable cards refresh provider positions in limited batches; pending local positions survive cloud errors and are acknowledged only within a bidirectional position tolerance.

## Account history and provider continuation in 0.9.0

The native account history and per-series history endpoints now supply watched flags and timestamps from other devices. Native Keep Watching supplies the current episode or its returned next episode after completion. In Progress, series labels, card marks, details and Viewing history use these encrypted per-profile account records alongside pending local checkpoints. Next-episode selection uses Paramount’s returned nextVideo, and the pre-end button uses endCreditsChapterTime. This supersedes the 0.8.0 inferred queue and custom completion countdown. See [ACCOUNT_VIEWING.md](ACCOUNT_VIEWING.md).
