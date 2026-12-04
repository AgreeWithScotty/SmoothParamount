# Smooth Paramount 0.4.0

Android TV / Google TV client for the onn 4K remote. Package `com.agreewithscotty.smoothparamount`. Version `0.4.0-compose-tv-private` (versionCode 4).

## Design

**Ledger.** The screen is a typeset catalog in three columns on a warm ink ground (`#12110E`), with paper type (`#F3EEE4`) and a single amber (`#E2A23A`) for the focused item. The left column is a vertical index of sections. The center is one vertical list, one title per row. The right column is the focused title in a serif at 30–34sp, its synopsis, one still, and the actions. There is no hero banner and no horizontal poster row.

Margins are 48dp from the left and right edges and 28dp from the top and bottom, about five percent of a 1080p TV frame, so the type stays inside a typical overscan. List titles are 22sp, section labels 20sp, body 18sp, meta 16sp. The only motion is the list scrolling to the selection and the amber rule appearing. Posters are confined to the right-hand still. The launcher banner is the same ink, amber rule, and two type lines, drawn as a vector so it stays sharp at 4K.

## Navigation

```
Welcome
  Activation code  ->  Code  ->  (signed in) Profiles?  ->  Home
  Email            ->  Password -> (signed in) Profiles? ->  Home
  Browse the catalog -> Home

Spine: Home, TV, Movies, Collections, Live, Sports, My List, In Progress, Search, Settings
  each section remembers the list stack and the selected row

Home row            -> that row’s titles, or Sign in if the row needs an account
TV group            -> series -> seasons -> episodes
Movies genre        -> every title in that genre
Collection          -> hub -> hub videos
Live channel        -> that channel’s listings
Sports              -> the same open rules as the row’s kind
Search field        -> results
Settings            -> Sign in, Diagnostics, or Profiles
Play / Watch live   -> Player
Back                -> outward, never out of the app from the spine or Welcome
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

Three panes: spine, list, inspector. The focused pane is the one whose selection is amber. A 4dp amber rule sits on the focused list row, and that row’s panel is `#2A261F`.

- Up and down move inside the current pane and stop on the first or last item. They do not wrap and they do not leave the pane.
- Left from the inspector returns to the list. Left from the list returns to the spine. Left on the spine stays.
- Right from the spine enters the list when it has rows. Right from the list enters the inspector when that row has actions. Right on the inspector stays.
- OK on the spine enters the list. OK on a list row opens or plays it. OK on an inspector action runs that action.
- While a list is loading, focus stays where it was. Back still works. A failure row is selectable.
- Each section stores its stack of lists and the selected index. Returning with Back restores that index and scrolls it into view. Moving along the spine and coming back does the same.
- A held D-pad is delivered as key repeats. Once `repeatCount` is 4 or more, each repeat moves 8 rows. The selection stays on screen because the list scrolls to it.
- The search field and the email/password fields take OK as “show the keyboard”. Up and down leave the field. Back is not consumed by the field.

The player takes over the screen. Its own list is Play or pause, Back 10 seconds, Forward 10 seconds, Subtitles and audio, Close. Up and down stay inside that list. Subtitles and audio opens the tracks Media3 reported; OK selects one; Back closes the track list and stays in the player. Back from the transport closes the player and restores the list selection underneath.

## Remote

onn 4K (Google TV) keys this app handles:

| Key | Action |
|---|---|
| `DPAD_UP` / `DPAD_DOWN` | Previous or next item in the focused pane. Repeats of 4 or more jump 8 rows. |
| `DPAD_LEFT` / `DPAD_RIGHT` | Move between spine, list, and inspector, as above. |
| `DPAD_CENTER`, `ENTER`, `NUMPAD_ENTER` | Activate the focused item. |
| `BACK` | Player track list, then player, then inspector, then the parent list, then the spine. On Welcome and on the spine, Back stays in the app. On the code or password screen, Back cancels and returns to Welcome. A second Back within 40ms is ignored so one press delivered twice cannot pop two screens. |
| `MEDIA_PLAY_PAUSE`, `MEDIA_PLAY` | In the player, toggle play. On a playable row, start playback (resume when a position exists and the row is not live). |
| `MEDIA_PAUSE` | Pause. |
| `MEDIA_FAST_FORWARD` / `MEDIA_REWIND` | Seek 10 seconds. A repeat seeks 30 seconds. Ignored for live. |
| `SEARCH` | Open Search and focus the list. |
| `CHANNEL_UP` / `CHANNEL_DOWN` | Previous or next row while the Live list or a listings list is focused. |
| `HOME` | Not handled. Google TV leaves the app. |
| Voice / `ASSIST` | Not handled. The microphone button is delivered to Google Assistant, not to this app. |
| App shortcut buttons | Not delivered to an ordinary app. They are launched by the system. |

Welcome’s first focus is Activation code, then Email and password, then Browse the catalog.
