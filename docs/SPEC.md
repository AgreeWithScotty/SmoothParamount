# Smooth Paramount 0.14.0

Android TV / Google TV client for the onn 4K remote. Package `com.agreewithscotty.smoothparamount`. Version `0.14.0-series` (versionCode 24).

## Design

Home uses actual provider artwork, a featured program, horizontal poster rows and a collapsible left drawer. All screens share native blue/cyan focus, typography, glass surfaces and action styling. Seasons have numbered cards, episodes/history have wide progress cards, libraries use responsive poster grids, and search uses a field/action row above results. Profiles use avatar galleries; account/settings/help use icon dashboards. Long title information scrolls above persistent horizontal actions. Native account forms, confirmations and compact player panels share the same system. See [SCREEN_DESIGN.md](SCREEN_DESIGN.md), [TV_DESIGN.md](TV_DESIGN.md) and the [remote map](REMOTE_AND_EPISODES.md).

## Navigation

```
Welcome
  Activation code  ->  Code  ->  (signed in) Profiles?  ->  Home
  Email            ->  Password -> (signed in) Profiles? ->  Home
  Browse the catalog -> Home

Masthead: Home, TV, Movies, Collections, Live, Sports, My List, In Progress, Search, Settings
  left and right move sections; down enters the spread
  each section remembers the stack and the selected tile

Home row            -> that row’s titles, or Sign in if the row needs an account
TV group            -> series page: season selector -> episode shelf -> episode details
Movies genre        -> every title in that genre
Collection          -> hub -> hub videos
Live channel        -> that channel’s listings
Sports              -> the same open rules as the row’s kind
Search field        -> results
Settings            -> Sign in, Diagnostics, or Profiles
Play / Watch live   -> Player
Back                -> actual parent, root menu, Home root, then Android TV; no exit gate
```

Multiple profiles are offered after a real sign-in when the account returns more than one. Back from the picker keeps the profile Paramount+ already marked active and opens Home. Choosing a row calls the switch endpoint and then opens Home.

## What each screen loads

| Screen | Load | Empty / error |
|---|---|---|
| Welcome | Nothing | — |
| Activation code | Code request, then poll until success, expiry, or cancel | The code or the failure code |
| Email | Login, then account status | `SIGN_IN_FAILED` or the service code |
| Profiles | `accountProfiles` | — |
| Home | Every home configurator page | Try again, or Sign in |
| TV | Show groups, then every show in the chosen group | Try again if the group is shorter than `totalShowGroupCount` |
| Movies | Genres, then every page of the chosen genre | The count is the playable titles reached |
| Collections | Home rows whose model is `promotion` or `brands`, then the hub, then its videos | Try again |
| Live | Every channel page, then that channel’s listings | A listing without a content id is shown and is not playable |
| Sports | Sports show group, Sports movies, sports-named channels, sports schedule rows | Whatever subset returned |
| My List | Native TV watchlist plus encrypted per-profile shelf and pending changes | “Your My List is empty”, or saved rows with Retry My List |
| In Progress | Native account Keep Watching current/next episode plus pending local checkpoints | “Nothing in progress”, or a refresh notice with retained account data |
| Search | `contentsearch` for the submitted text | The field and the Search row stay |
| Series | About, seasons, and non-season sections | “NO_SEASONS” if the menu yields nothing |
| Episodes | Every page of that section and season | The season’s `itemCount` |
| Player | Session-token plan for the content id | “No playback session” or the player error name |
| Settings | Sign-in state, diagnostics, version | — |
| Diagnostics | The last 40 redacted lines: stage, outcome, HTTP status | “No requests yet” |

Personalized home carousels that answer `SIGN_IN_REQUIRED` show one row, “Sign in to open this”. Playback before sign-in returns to Welcome with “Sign in to play.”

## Focus

The top masthead is one focus stop. Left and right move between sections and load that section. Down or OK enters the spread on the restored tile. Up on the masthead stays.

Inside the grid, Left/Right moves one column in the same row and Up/Down moves one row. Focus does not wrap; Up from the first row returns to the masthead. A short final row clamps to the nearest remaining tile. The grid scrolls only enough to keep the selection visible. Settings, search, diagnostics and profile lists move one row at a time. Channel Up/Down retains channel-list order.

OK on the masthead enters the grid. OK on a tile opens its destination or title actions. Back pops a nested destination regardless of menu focus and restores its parent snapshot, selection and viewport. At a root page Back focuses the masthead; from a non-Home root menu it returns to Home, and from the Home root menu it exits without confirmation. Welcome exits directly unless it was opened by a browse/title sign-in action, in which case it returns to that caller. The keyboard dismisses before screen navigation. See [BACK_NAVIGATION.md](BACK_NAVIGATION.md) for every current screen and overlay.

The player takes over the screen. Its bottom controls are Play or pause, Subtitles and audio, and Close, with Try again after an error. Left/Right seek 15 seconds while preserving pause state. Up and Down reveal the controls and move within them. Subtitles and audio opens the tracks Media3 reported; OK selects one; Back closes the track list and stays in the player. Back from the transport closes the player and restores the list selection underneath.

## Remote

onn 4K (Google TV) keys this app handles:

| Key | Action |
|---|---|
| `DPAD_UP` / `DPAD_DOWN` | On the masthead, Down enters content and Up stays. In the grid, move one row per repeat; Down stays on a final row. |
| `DPAD_LEFT` / `DPAD_RIGHT` | On the masthead, the previous or next section. In the grid, move one column. No wrap. |
| `DPAD_CENTER`, `ENTER`, `NUMPAD_ENTER` | Activate the focused item. |
| `BACK` | Keyboard/active overlay first; player returns to its caller; nested pages pop their actual parent whether list or menu has focus. Root list -> menu; non-Home root menu -> Home root; Home root -> finish. Forms, PIN and authentication cancel to their caller. No exit gate. System Back dispatch and a 40ms duplicate guard prevent one event popping two destinations. |
| `MEDIA_PLAY_PAUSE`, `MEDIA_PLAY` | In the player, toggle play. On a playable row, start playback (resume when a position exists and the row is not live). |
| `MEDIA_PAUSE` | Pause. |
| `MEDIA_FAST_FORWARD` / `MEDIA_REWIND` | Single press seeks 15 seconds; held scrubbing increases the step with repeat throttling. Pause is preserved. Ignored for live. |
| `SEARCH` | Open Search and focus the list. |
| `CHANNEL_UP` / `CHANNEL_DOWN` | Previous or next row while the Live list or a listings list is focused. |
| `HOME` | Not handled. Google TV leaves the app. |
| Voice / `ASSIST` | Not handled. The microphone button is delivered to Google Assistant, not to this app. |
| App shortcut buttons | Not delivered to an ordinary app. They are launched by the system. |

Welcome’s first focus is Activation code, then Email and password, then Browse the catalog.

## ONN 0.4.4 corrections

OK on a movie or episode opens its native title panel. Up/Down selects Play, Resume when a mark exists, or Save/Remove; OK performs it and Back returns to the selected tile. A series has a Save series/Remove series action and a saved series reopens its seasons. Player controls hide after five seconds, and a D-pad press shows them again. Audio/subtitle Back closes the track picker first. Media Play plays rather than toggles; Media Pause pauses. Leaving the app pauses playback. Errors offer Try again to obtain a fresh playback plan.

## Activation 0.4.5

The service timing fields are milliseconds. Automatic polling follows the returned interval. Check now triggers an immediate serialized status request. Cancel and Back stop polling. Get a new code replaces the challenge; an expired code is cleared. Temporary request failures leave the retry loop active and show a status message.

## Requested TV features in 0.5.0

See [FEATURE_PARITY.md](FEATURE_PARITY.md) for the complete supplied checklist and provider limits. The former 0.5.0 double-Back exit gate was removed in 0.7.1 after the Android TV navigation review. Hold OK on a program opens actions. Selected-program hero art and optional audible previews occupy the fitted right panel, with a black information column on the left. Unknown viewing status is blank. Playback Left/Right seeks 15 seconds while preserving pause state; Up/Down reveals controls. MediaSession, timeline, checkpoints, retained diagnostics, Save/share and native profile PIN entry are implemented. Cloud My List and real PIN acceptance remain dependent on provider authorization.

## Native account and playback flows in 0.6.0

Welcome offers activation, email sign-in, catalog browsing, account creation and password recovery. Account forms use the D-pad to select fields; OK opens the keyboard, Left/Right changes a choice, and Back cancels and clears sensitive fields. The selected field/action scrolls into view. Profile lists also scroll and show provider avatars.

Account includes profile management, subscription details, signed-in devices, account reconnection and confirmed sign-out. Help explains provider billing/device-security flows. Settings include autoplay, default subtitles and viewing history. History retains completed marks and supports confirmed clearing on this TV.

Completion controls offer the actual next available episode, Replay and Return. A 15-second automatic-playback countdown appears when enabled; any remote input cancels it. Episode order and next seasons come from provider episode numbers and returned season availability. The player attaches its secure surface before DRM preparation, preserves local positions through retries and retains normal provider output-protection requirements.

## Remote and episode completion in 0.8.0

[REMOTE_AND_EPISODES.md](REMOTE_AND_EPISODES.md) maps every current screen and remote control to Android TV guidance, including text entry, focus borders, visible navigation, media keys, track-picker scrolling, held scrubbing, validated next-season continuation and retained watched/current progress. This version keeps the 0.7.1 Back contract.

## Account and provider continuation in 0.9.0

[ACCOUNT_VIEWING.md](ACCOUNT_VIEWING.md) supersedes the former local queue/countdown descriptions: native account history supplies watched flags, native Keep Watching selects the account current episode, nextEpisode.json selects its successor, and the supplied endCreditsChapterTime reveals the pre-end Next episode button. Back dismisses that prompt while credits continue. When enabled, Autoplay advances at actual playback completion.

## Compact player and seasons — 0.12.0

[PLAYER_CONTROLS.md](PLAYER_CONTROLS.md) supersedes the historic vertical player/15-second transport descriptions above. Current controls use ten-second seeks, compact icons and a slim timeline; they auto-hide while playing or paused. Provider-timed next controls use a small corner card. Sync notices stay in Settings/Diagnostics. Short show selection opens seasons first, then episodes and episode details. Branded blue actions are shared across browse, season and title screens.

## Entire-application visual system — 0.13.0

[SCREEN_DESIGN.md](SCREEN_DESIGN.md) supersedes the former generic grid/white utility-row descriptions. New native catalog, episode, season, search, profile, utility, authentication and confirmation surfaces share Home's visual hierarchy and blue/cyan focus. No provider/session/watched/DRM implementation is replaced by this UI change.

## Series content page — 0.14.0

See [SERIES_DESIGN.md](SERIES_DESIGN.md). Opening a show focuses a compact season/extras selector on the content page. Episode stills, synopses and provider metadata appear beneath it, with actual recommendation posters below. Play, My List and full About information remain small header actions. Each horizontal row and the vertical viewport retain position through child details/playback/related-series navigation. Episode image, synopsis and metadata fields survive catalog caching and encrypted per-profile history updates. Watched-state merge and provider progress dispatch semantics remain unchanged.
