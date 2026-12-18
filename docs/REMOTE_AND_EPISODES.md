# Remote navigation and episode viewing — 0.8.0

The native Android TV review uses [TV navigation](https://developer.android.com/training/tv/get-started/navigation), [Focus in Compose](https://developer.android.com/develop/ui/compose/touch-input/focus) and [TV playback controls](https://developer.android.com/training/tv/playback/controls). These call for reachable controls, predictable directional movement, a visible active control, focus restoration and scrolling, and consistent media controls. [Back navigation](BACK_NAVIGATION.md) remains the parent/exit contract.

| Screen/control | Remote behavior |
|---|---|
| Main navigation | Left/Right moves one section. The selected section scrolls into view, including Settings and Account. Down/OK enters content at its retained selection. Up stays in the menu. |
| Catalog, genres, collections, live channels, series/seasons, episodes, My List, In Progress and history | Left/Right moves one column within a row; Up/Down moves one row. Edges do not wrap or move sideways when Down is pressed on a short final row. Up from the first row focuses the menu. Repeated key events move one step each. Focused cards scroll into view. |
| Search, settings, account, diagnostics, help and account subpages | Up/Down moves one row. Each row is reachable without skipping actions after a held press. Left/Right has no unrelated Back action. |
| Welcome and activation | Up/Down selects one action. OK activates once on release; repeated OK events do not resubmit. Choices have a focus border and scroll into view. |
| Email/PIN/account/profile forms | Up/Down moves between fields, actions and Cancel. OK edits a text field or activates an action. Left/Right changes a selected option. When the keyboard is open, its native input handling owns text/cursor navigation; closing it restores app focus. |
| Profiles | Initial selection is the active profile. Up/Down follows the visible vertical order and scrolls it into view. OK selects; a required PIN remains enforced. |
| Program details/actions | Up/Down moves between visible bordered actions. Left/Right stays in this vertical panel; Back closes it. A pending resume check offers Cancel rather than moving a selected action underneath the user. Completed programs offer Play again. A series with an unfinished local episode offers Resume episode. |
| Playing/paused video | Center toggles play/pause on the primary transport. Up/Down reveals information without pausing, then navigates the visible vertical actions. OK activates a selected secondary action. Left/Right seeks 15 seconds; holding scrubs in increasing 30/60-second steps, throttled to avoid processing every hardware repeat. Pause state is preserved. |
| Audio/subtitle picker | Up/Down selects a track; OK applies it. Current tracks are marked. Long lists scroll to the selection. Back closes only the picker. Dedicated media Play/Pause/Stop/FF/Rewind remains available. |
| Media buttons | Play plays, Pause pauses, Play/Pause toggles; Stop leaves playback. Next starts the actual resolved following episode when available. These act once for toggle/next actions and work independently of picker focus. In browse, Play starts/resumes the selected program, or resumes a series' unfinished episode. |
| Completion | Next episode, Replay and Return are reachable. If lookup fails, Retry next episode is explicit. Selection does not shift to a different action merely because a late next-episode result arrives after user input. |
| System buttons | Home, volume, power and voice retain system behavior. No Menu button is required to reach app functions. |

## Episode continuation

The queue resolves the current content ID inside its actual provider season. It follows pagination, verifies the current episode exists, uses provider episode numbering or returned order, and advances to the next returned season when necessary. Empty returned seasons can be skipped. No title, sibling series, stream URL or episode ID is invented.

The candidate carries its own series, season, episode, source season and list. Advancing replaces the displayed season when needed, selects the new episode and keeps its correct title panel beneath the player. Each playback session has a fresh Compose player state and unique MediaSession identity; completion state cannot leak into the following episode. Late queue results are tied to the current playback generation.

When Autoplay is enabled (the default), completion starts a cancellable 15-second countdown after the next candidate is available. Any remote input cancels the countdown. Autoplay off retains manual Play next episode. The final available episode shows End of available episodes. A request failure exposes Retry rather than claiming the series ended. The actual provider playback request still determines whether the subscription and content permit playback.

## Watched, current episode and time remaining

Per-profile encrypted marks retain actual position, known duration, current completion and whether the episode has been watched before. A later pause/stop event cannot erase completion. Starting again or seeking can create a rewatch position while retaining the prior watched badge. Returning to browse, opening a title and signed upgrades use the same persisted marks.

Episode/movie cards show Watched, Unwatched or In progress when known, plus percent/time left and a progress bar. Details show elapsed/total time and remaining minutes. Series cards/details identify the most recently played episode as Continue or Last watched; one completed episode is never labeled as a completed series. The player shows elapsed, duration and remaining clock time. Unknown duration or viewing state is not fabricated.

Visible playable cards refresh provider position in batches of four with per-profile throttling, covering the visible grid rather than only six selected/following titles. Local playback saves before cloud work. Pending local positions survive cloud failures and are protected from stale remote reads. Cloud acknowledgement must match the submitted position within 15 seconds in either direction, so an older larger position cannot automatically confirm a rewind. Completion records are based on local playback ending or a returned position reaching a known duration; the provider does not supply a full historical watched ledger through the position endpoint, so the app cannot reconstruct missing historical completion events.

The signed APK is assembled with the original application ID/key. This review adds no claim of new provider-account or protected-playback verification.
