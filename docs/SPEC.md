# Smooth Paramount 0.6.0

Android TV / Google TV client for the onn 4K remote. Package `com.agreewithscotty.smoothparamount`. Version `0.6.0-native-tv` (versionCode 11).

## Design

**Magazine.** Each screen is a scrollable spread of artwork, not a text menu and not a hero banner with horizontal rows. Tiles use Paramount+ posters, hero landscapes, title logos, promo art, and channel logos. A repeating spread places one wide feature tile, two tiles stacked beside it, then three smaller tiles, and that pattern continues down the page. The first screen shows the last cached rows immediately, then replaces them from the network without moving focus. A section asks for one page and paints it before the next page. Further pages load when focus nears the end. Home rows, show groups, and genres pick up artwork after the titles are on screen, several requests at once. Portrait tiles are 2:3 and use the poster. Landscape tiles are 16:9 and use the hero or thumbnail. Art is fitted inside the tile, and the title stays visible. Poster requests are 400px wide and landscapes 800px wide.

Type is a heavy sans-serif. The screen title is a masthead. Section names sit in one compact line across the top. Every tile shows its title. On a focused tile one line of meta sits under the title. Focus scales the tile to 1.04 in about 120ms and draws a 3px white outline.

A series page lays the show’s landscape hero full-bleed behind the spread, with the title logo when the service returned one, and season tiles that carry the poster. Episodes are thumbnail tiles. The live guide uses the same tile chrome. Channel logos are fitted inside the tile so the mark stays whole. Margins are 48dp horizontal and 24dp vertical. Poster requests are 400px wide and landscapes 800px wide.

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
TV group            -> series -> seasons -> episodes
Movies genre        -> every title in that genre
Collection          -> hub -> hub videos
Live channel        -> that channel’s listings
Sports              -> the same open rules as the row’s kind
Search field        -> results
Settings            -> Sign in, Diagnostics, or Profiles
Play / Watch live   -> Player
Back                -> outward; two distinct root presses within three seconds exit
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
| My List | On-device shelf for the active profile | “Nothing saved on this device” |
| In Progress | On-device marks, plus keep-watching when signed in | “Nothing in progress”, or an explicit unrecognized-list row |
| Search | `contentsearch` for the submitted text | The field and the Search row stay |
| Series | About, seasons, and non-season sections | “NO_SEASONS” if the menu yields nothing |
| Episodes | Every page of that section and season | The season’s `itemCount` |
| Player | Session-token plan for the content id | “No playback session” or the player error name |
| Settings | Sign-in state, diagnostics, version | — |
| Diagnostics | The last 40 redacted lines: stage, outcome, HTTP status | “No requests yet” |

Personalized home carousels that answer `SIGN_IN_REQUIRED` show one row, “Sign in to open this”. Playback before sign-in returns to Welcome with “Sign in to play.”

## Focus

The top masthead is one focus stop. Left and right move between sections and load that section. Down or OK enters the spread on the restored tile. Up on the masthead stays.

Inside a magazine spread, one press moves to a geometric neighbor:

- A tile is to the right only when its left edge is at or past the current tile’s right edge. The same edge rule applies to left, up, and down, so a tile beside a tall feature is not “down” and a tile under the feature is not “right”.
- Among those tiles, the one whose center is closest wins. A tie takes the lower index.
- Focus does not wrap. Up from a tile with nothing above returns to the masthead. Left from the feature stays on the feature.
- The feature is index 0. The tile on its upper right is index 1. The first tile under the feature is index 3, so one Down from the feature lands there and one Up returns to the feature.

Settings, search, diagnostics, and the profile list are a single column. Up and down move one tile. Up from the first tile returns to the masthead.

Channel Up and Channel Down on Live and on a guide move one title in list order, which is the channel order, not the geometric step.

A held D-pad arrives as repeats. Once `repeatCount` is 4 or more, each repeat jumps 6 tiles in reading order (one full spread) and stops at the ends. The spread scrolls so the focused tile stays on screen.

OK on the masthead enters the spread. OK on a tile opens or plays it. Back pops a nested spread, then returns to the masthead, and on the masthead or Welcome it shows the exit prompt; a second distinct press within three seconds exits. Each section remembers its stack and index. The search field and the email and password fields take OK as “show the keyboard”.

The player takes over the screen. Its bottom controls are Play or pause, Subtitles and audio, and Close, with Try again after an error. Left/Right seek 15 seconds while preserving pause state. Up and Down reveal the controls and move within them. Subtitles and audio opens the tracks Media3 reported; OK selects one; Back closes the track list and stays in the player. Back from the transport closes the player and restores the list selection underneath.

## Remote

onn 4K (Google TV) keys this app handles:

| Key | Action |
|---|---|
| `DPAD_UP` / `DPAD_DOWN` | On the masthead, Down enters the spread and Up stays. In the spread, move to the geometric neighbor. Repeats of 4 or more jump 6 tiles. |
| `DPAD_LEFT` / `DPAD_RIGHT` | On the masthead, the previous or next section. In the spread, the geometric neighbor. No wrap. |
| `DPAD_CENTER`, `ENTER`, `NUMPAD_ENTER` | Activate the focused item. |
| `BACK` | Player track list, then player, then inspector, then the parent list, then the spine. On Welcome and on the spine, the first Back shows the exit prompt and a second distinct press within three seconds exits; held repeats count once. On the code or password screen, Back cancels and returns to Welcome. A second Back within 40ms is ignored so one press delivered twice cannot pop two screens. |
| `MEDIA_PLAY_PAUSE`, `MEDIA_PLAY` | In the player, toggle play. On a playable row, start playback (resume when a position exists and the row is not live). |
| `MEDIA_PAUSE` | Pause. |
| `MEDIA_FAST_FORWARD` / `MEDIA_REWIND` | Seek exactly 15 seconds per event, preserving pause state. Ignored for live. |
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

See [FEATURE_PARITY.md](FEATURE_PARITY.md) for the complete supplied checklist and provider limits. Root Back now requires a second distinct press within three seconds; holding Back counts once. Hold OK on a program opens actions. Selected-program hero art and optional audible previews occupy the fitted right panel, with a black information column on the left. Unknown viewing status is blank. Playback Left/Right seeks 15 seconds while preserving pause state; Up/Down reveals controls. MediaSession, timeline, checkpoints, retained diagnostics, Save/share and native profile PIN entry are implemented. Cloud My List and real PIN acceptance remain dependent on provider authorization.

## Native account and playback flows in 0.6.0

Welcome offers activation, email sign-in, catalog browsing, account creation and password recovery. Account forms use the D-pad to select fields; OK opens the keyboard, Left/Right changes a choice, and Back cancels and clears sensitive fields. The selected field/action scrolls into view. Profile lists also scroll and show provider avatars.

Account includes profile management, subscription details, signed-in devices, account reconnection and confirmed sign-out. Help explains provider billing/device-security flows. Settings include autoplay, default subtitles and viewing history. History retains completed marks and supports confirmed clearing on this TV.

Completion controls offer the actual next available episode, Replay and Return. A 15-second automatic-playback countdown appears when enabled; any remote input cancels it. Episode order and next seasons come from provider episode numbers and returned season availability. The player attaches its secure surface before DRM preparation, preserves local positions through retries and retains normal provider output-protection requirements.
