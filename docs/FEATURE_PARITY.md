# Requested TV feature checklist — Smooth Paramount 0.5.0

The supplied Smooth Prime 0.1.21 list is the feature reference. Paramount retains its own branding, navigation sections and provider protocol. “Implemented” describes source behavior; live account/provider checks are recorded separately in the package validation report.

| Requested behavior | Paramount implementation / boundary |
|---|---|
| Android TV launcher, remote interface, full-screen, keep awake | Native Compose TV launcher and `FLAG_KEEP_SCREEN_ON`; no web renderer. |
| Original fonts, artwork and styling | Paramount artwork/title logos and the existing Paramount sans-serif typography; Amazon branding is not copied. |
| Provider sign-in, retained session, startup account header, sign-out cleanup | Native Paramount TV activation or email sign-in, authenticated status verification, encrypted retained cookies/profile display name, and cache/session/shelf cleanup on sign-out. |
| Account area and profile picker, active/kids/PIN indicators | Account navigation at the right of the masthead; current-profile header; active, kids and PIN-required labels from provider profile fields. |
| Profile PIN entry | Native masked four-digit form and Paramount’s published `isValidParentalControlPIN` operation. Switching is blocked until a required PIN is accepted. Real PIN verification remains account-dependent and unverified on the test account. |
| Per-profile My List, progress and resume | Encrypted shelf keyed by the authenticated active profile; switching clears cached personalized screens and navigation/resume memory. |
| Movies, TV, In Progress, Extras/services, Watchlist, Search, Settings | Paramount has Home, TV, Movies, Collections, Live, Sports, My List, In Progress, Search, Settings and Account. Collections is the closest equivalent to provider extras; Amazon channel storefronts are not introduced. |
| Menu preloading and startup presentation | Home opens from cache when available; first pages of the remaining main menus preload in the background. No second sign-in/startup presentation is inserted during menu changes. |
| Genre browsing, independent menu positions, restored genre/title and Back paths | Per-section frame stacks preserve the selected title, nested genre/series/season and pagination cursor. |
| Show/season/episode navigation and season artwork | Provider show menus, season availability and episode pages; provider season/show assets are retained. |
| Distinct genre art and further catalog/episode pages | Existing concurrent artwork decoration and forward pagination; a failed additional page now has a retry action. |
| Provider search | Paramount content search with empty/no-results/error states. |
| Hold OK and saved-list options | A distinct held OK opens the selected title’s actions without opening the series or starting playback. |
| Add/remove and verified result | Local saves are written, decrypted and checked before success is displayed. Labels explicitly say “on this TV.” The published cloud mutation and read-back verification are implemented, but cloud authentication is rejected on the current TV session; cloud success is not claimed. |
| Selected-program hero, provider logos, small text fallback | The selected title drives the hero; provider logos are preferred and text is the fallback. |
| Black information column, narrow fade, fitted right-side art | Native left information panel and an 18dp fade at the media edge; artwork and preview surfaces use Fit rather than a cropped zoom. |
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
| Read provider resume, Resume/Start over, initial Resume focus | Details checks the selected content’s provider position and combines it with the local position; the farthest positive point wins. Resume is first. Progress checking offers Retry on failure and does not silently start a program. |
| Cancel preserves the saved position | Checking/canceling details writes no playhead. A playback request can also be canceled before the player opens. |
| Upload progress and check after acknowledged final save | The known Paramount beacon runs on a serial background worker. The selected content’s streams endpoint is read afterward to check visibility; an unconfirmed save produces a notice. |
| Local position when cloud saving fails | Local persistence precedes cloud work and is retained on failure. The player shows the cloud-save notice. |
| Watched/Unwatched/In Progress, played/time-left, card bars | A known mark supplies labels and a progress bar. Completion is retained as Watched. Unknown status is blank; missing provider progress is not treated as Unwatched. |
| Estimated time marked `~` | No estimated timing is fabricated. Labels use actual player/provider duration; time-left is omitted when duration is unknown. |
| Background visible-title progress refresh | Selected/visible playable IDs refresh with throttling; exact content ID and profile checks prevent mixing titles or profiles. |
| Trailer/sibling-episode protection | Preview plans cannot checkpoint; resume requests use the exact selected ID and reject a different returned ID. |
| Refresh after playback/final reporting | Local viewing state revises immediately on checkpoint; cloud confirmation updates the visible notice, and visible-title reads refresh the provider position. |
| Root Back prompt, second press within three seconds, held-Back protection | First distinct root Back shows “push back again to exit.” A second within three seconds exits. Native Back dispatch handles repeats as one press. |
| Complete diagnostic report, Save/share, original filename | A retained JSONL journal in app-private storage, Settings access, Android document Save and share chooser, and `diagnostic-report.jsonl`. A canceled chooser is not reported as a successful transfer. |
| History retained through signed updates and diagnostic detail | App data is preserved by in-place signed updates. Records include timestamps/version, stages, attempts, HTTP/timing/redirect structure, parser shape, player events, explicit outcomes and exception locations. |
| Exclude private diagnostic values | No response bodies, passwords, PINs, codes, cookie/token values, private account IDs or media URLs are logged. Defensive filtering also redacts sensitive key/value pairs and URLs. |
| Signed upgrades, versioned APK/source/checksums, rollback | Original private-preview key and application ID retained; package folder includes APK, source ZIP, checksums and evidence. Older packages remain. |
| Main/testing only; no release/ScottyWins changes | Source and test packages are pushed only to existing main and testing. Release, Pages and publication workflows are untouched. |

## Provider verification still required

Cloud My List writes and real PIN acceptance are **not complete operationally** on the current native TV session. The provider website’s published GraphQL operations are implemented, but its account resolver does not accept that session. Cloud reads/writes therefore fail explicitly rather than showing an anonymous empty list or pretending a write succeeded. Local saves remain functional and are labeled separately.

Provider sources checked December 9, 2026: [Paramount profiles and PINs](https://cbsi.my.salesforce-sites.com/CBSi/articles/en_US/Knowledge/PD-What-are-profiles-and-how-do-they-work-on-paramount), [Paramount My List](https://cbsi.my.salesforce-sites.com/CBSi/articles/en_US/Knowledge/PD-How-do-I-add-shows-and-movies-to-My-List), and the published Paramount web bundles referenced in `source/android-tv/evidence/feature-contracts-2026-12-09.json`. No Amazon protocol or private signing/account data is copied.

## Current device limitation

On December 9, the ONN rendered the selected movie and its trailer, but protected seeking/reopening encountered `ERROR_DRM_INSUFFICIENT_OUTPUT_PROTECTION`. The platform reported connected HDCP_NONE while the device supports HDCP 2.3. Remote seek timing/pause state was checked; successful protected playback after seeking is not claimed. The secure native surface and normal provider license policy remain in use. See [Android MediaDrm HDCP values](https://developer.android.com/reference/android/media/MediaDrm) and [CryptoException output-protection errors](https://developer.android.com/reference/android/media/MediaCodec.CryptoException).
