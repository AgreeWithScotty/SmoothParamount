# Remote navigation and episode viewing — 0.11.0

The native Android TV review uses [TV navigation](https://developer.android.com/training/tv/get-started/navigation), [Focus in Compose](https://developer.android.com/develop/ui/compose/touch-input/focus) and [TV playback controls](https://developer.android.com/training/tv/playback/controls). These call for reachable controls, predictable directional movement, a visible active control, focus restoration and scrolling, and consistent media controls. [Back navigation](BACK_NAVIGATION.md) remains the parent/exit contract.

| Screen/control | Remote behavior |
|---|---|
| Main navigation | The left drawer uses Up/Down to move one section. The selected item scrolls into view. Right/OK enters content at its retained selection. Left stays in the drawer. |
| Home featured title and provider rows | Right/OK from the drawer enters the retained featured action/card. Down from the feature enters the first row, Up from that row returns to the featured action. Left/Right follows the row, with Left at its first item returning to the drawer. Up/Down changes rows and restores each row’s selection. See all opens that actual collection. Parent and both scroll axes are retained. |
| Catalog, genres, collections, live channels, series/seasons, episodes, My List, In Progress and history | Left/Right moves one column within a row; Up/Down moves one row. Edges do not wrap or move sideways when Down is pressed on a short final row. Up at the first grid row stays in place; Left from the first column focuses the drawer. Repeated key events move one step each. Focused cards scroll into view. |
| Search, settings, account, diagnostics, help and account subpages | Up/Down moves one row. Each row is reachable without skipping actions after a held press. Left focuses the navigation drawer; Right stays in the utility list. Back retains the actual-parent contract. |
| Welcome and activation | Up/Down selects one action. OK activates once on release; repeated OK events do not resubmit. Choices have a focus border and scroll into view. |
| Email/PIN/account/profile forms | Up/Down moves between fields, actions and Cancel. OK edits a text field or activates an action. Left/Right changes a selected option. When the keyboard is open, its native input handling owns text/cursor navigation; closing it restores app focus. |
| Profiles | Initial selection is the active profile. Up/Down follows the visible vertical order and scrolls it into view. OK selects; a required PIN remains enforced. |
| Program details/actions | Left/Right moves between the horizontal actions and scrolls the selected action into view. Up/Down stays in the action row; Back closes the title screen. A pending resume check offers Cancel rather than moving a selected action underneath the user. Completed programs offer Play again. A series with an unfinished local episode offers Resume episode. |
| Playing/paused video | Center toggles play/pause on the primary transport. Up/Down reveals information without pausing, then navigates the visible vertical actions. OK activates a selected secondary action. Left/Right seeks 15 seconds; holding scrubs in increasing 30/60-second steps, throttled to avoid processing every hardware repeat. Pause state is preserved. |
| Audio/subtitle picker | Up/Down selects a track; OK applies it. Current tracks are marked. Long lists scroll to the selection. Back closes only the picker. Dedicated media Play/Pause/Stop/FF/Rewind remains available. |
| Media buttons | Play plays, Pause pauses, Play/Pause toggles; Stop leaves playback. Next starts the actual resolved following episode when available. These act once for toggle/next actions and work independently of picker focus. In browse, Play starts/resumes the selected program, or resumes a series' unfinished episode. |
| Completion | Next episode, Replay and Return are reachable. If lookup fails, Retry next episode is explicit. Selection does not shift to a different action merely because a late next-episode result arrives after user input. |
| System buttons | Home, volume, power and voice retain system behavior. No Menu button is required to reach app functions. |

## Provider account history and episode continuation

The active behavior is documented in [ACCOUNT_VIEWING.md](ACCOUNT_VIEWING.md). Native account and per-series history supply watched flags, positions and timestamps from other devices. Keep Watching supplies current/next episode models. Imports remain profile-scoped and encrypted; pending local checkpoints are preserved, and local-history clearing retains imported account records.

Next-episode choice comes from Paramount's continuous-play nextEpisode response. The app resolves a season screen only to display that exact supplied content ID, not to choose an alternative. The provider's endCreditsChapterTime reveals Next episode and Watch credits before completion. Back dismisses the prompt and continues credits. No arbitrary near-end fallback is used. At actual completion, enabled Autoplay starts the returned next episode; the previous custom 15-second countdown is removed.

Cards/details/player retain watched, current episode, elapsed/total and remaining-time indicators. Unknown state or duration is not fabricated. The signed update adds no new claim of provider-account or protected-playback verification.
