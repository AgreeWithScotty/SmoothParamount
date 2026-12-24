# Paramount account viewing — 0.9.1

The source for cross-device history, current episodes and next-episode choice is Paramount's native Android TV API, using the authenticated active profile. No website session, locally inferred episode ordering or guessed end-of-episode timing is required.

| Purpose | Native route / returned fields |
|---|---|
| Account watched history | `GET /apps-api/v3.0/androidtv/video/streams/history.json`; `history[]`, `contentId`, `contentTitle`, `medTime`, `timestamp`, `hasWatched`, `canModel`. |
| Watched state within a series | `GET /apps-api/v3.0/androidtv/video/show/{showId}/streams/history.json`; the same history records for the opened series. |
| Account current episode | `GET /apps-api/v3.1/androidtv/video/keepwatching/watch-history.json`; `keepWatching`/`carousel`, `currentEpisodeCANModel`, `nextEpisodeCANModel`, `hasFinishedCurrentEpisode`, `medTime`, `timestamp`. |
| Next episode | `GET /apps-api/v3.0/androidtv/continuousplay/shows/{showId}/content/{contentId}/nextEpisode.json`; `nextVideo`. A returned null is the end state; malformed responses and failures offer retry. |
| Pre-end Next episode prompt | The current episode's `endCreditsChapterTime` metadata. The app retains it through catalog, history, cached entries and playback. |

These contracts and serialized field names were read from the installed Paramount Android TV client, version 17.6.0, for interoperability. The evidence summary is in `source/android-tv/evidence/account-viewing-contracts-2026-12-20.json`. Provider binaries, raw account responses and private analysis files are not distributed.

## Account imports

Startup, restored profile selection and app resume refresh account data with a one-minute throttle. In Progress, Viewing history and their explicit Refresh Paramount+ history action use the same import. Opening a series also refreshes its per-series watched records. Provider history uses `hasWatched`; the app does not label earlier episodes watched merely because a later episode exists in Keep Watching.

When Paramount reports the current episode finished, the returned `nextEpisodeCANModel` becomes the series' Continue target, even at position zero. A previously watched episode selected for a rewatch still starts from that account-selected position. History, current cursors and local checkpoints are stored separately within the existing encrypted per-profile shelf. Local-history clearing retains imported account history. Newer account timestamps can supersede older TV state; pending newer local checkpoints remain protected until synchronization.

History and current-episode imports are applied independently, so a failure in one does not discard the other. Failures keep cached account data, show a notice and provide Refresh. An incomplete or unrecognized response is reported rather than silently presented as complete. The app shows the records Paramount actually returns, not a fabricated lifetime history.

## Provider-selected continuation

The next candidate is read from Paramount's `nextEpisode.json` response. Its content ID and series are checked, and a repeated current ID is rejected. The app may load the candidate's season to restore the correct episode screen underneath playback, but never substitutes a locally chosen episode if that screen cannot load.

Before the episode ends, the supplied `endCreditsChapterTime` reveals a Next episode button and Watch credits action. Provider clock strings and numeric-second values are converted to player milliseconds, including fractional seconds. The prompt takes focus when normal transport is hidden; it does not steal focus from track selection or an active paused control. Back dismisses this prompt while credits continue. Pressing Next episode starts the returned episode. No arbitrary final-30-seconds or percentage fallback is used when Paramount provides no credits cue.

When playback reaches its end, Autoplay starts the returned next episode if enabled. The former custom 15-second completion countdown is removed. Autoplay off retains manual Play next episode. Provider lookup failures offer Retry; a returned null next episode shows the end state. Playback still uses the selected episode's normal provider entitlement, manifest and license response.

The APK is assembled and signed with the original application ID/key. No account values or watched titles appear in the build evidence or source package; no new protected-playback verification is claimed.

## Account-sync correction in 0.9.1

Native history reads now follow `totalCountInHistory`; Keep Watching follows `totalCount`. Requests send start/rows, process successive returned pages and reject a repeated page or incomplete result. Structural diagnostics record page offsets, returned/total counts, imported records and supplied watched/current flags without titles, IDs or raw account responses.

History uses the profile selected in the authenticated native session, matching the native repository's request map. The previous extra userId/platformType context is removed from history reads. This alignment alone is not evidence that a missing record exists at the provider.

Background account imports now refresh visible History and In Progress screens while preserving the selected content ID. Scalar resume-position reads preserve an explicit provider completion flag instead of reclassifying a completed episode as a rewatch based only on its position.

Successful HTTP and import counts establish the read path, not that every other player uploaded its progress. A Kodi watched mark may be local; another add-on must send progress to the same Paramount account/profile before this app can import it. Missing upstream watched flags are never invented. Private live-account observations are excluded from the repository and packages.

## Watched-state correction — 0.12.1

The app now treats progress read from the account at or beyond that exact video's provider-supplied full runtime as completion evidence. A zero or partial scalar progress value never establishes unwatched state. ID-only history records are enriched from `/v2.0/androidphone/video/cid/{contentId}.json`; the returned content ID must match. Metadata is cached for the client session. No percentage, near-end time allowance, inferred earlier episodes or invented runtime is used.

Lifetime watched evidence is retained independently of the current playback cursor. False/missing flags, equal-timestamp Keep Watching responses and scalar refreshes cannot erase an earlier watched viewing. A genuinely newer partial playback may be shown as a rewatch, retaining its watched badge. Completed current episodes are removed from In Progress; only a supplied native next episode can replace them. Refresh clears visible-progress and series throttles so it requests fresh account state.

Episode details also offer Mark watched. This explicit user action saves completion for the selected content ID/profile, uses its actual runtime, persists the local mark before account I/O, and queues the existing completion uploader. It does not mark other episodes. Completion confirmation accepts an explicit native flag or full-runtime read-back; failure of one native history endpoint no longer prevents checking another.

The native activity accepts the explicit `com.agreewithscotty.smoothparamount.VIEW_HISTORY` action to open the signed-in history screen directly. This starts no playback or preview and exposes no credentials. Aggregate `account_viewing_resolved` diagnostics distinguish retained watched records, completed playbacks, in-progress records and unknown records.

The encrypted saved shelf is now restored under its saved active-profile key before any network request. A temporary DNS/connection failure cannot switch labels to the empty device shelf. Stored cookies and profile identity survive offline local saves, without being treated as authenticated proof. Session verification retries during foreground use and on resume; explicit history refresh bypasses retry throttles. Successful history refresh retries pending genuine local completions, with per-content in-flight deduplication. Sign-out and explicit authentication rejection still clear the session.
