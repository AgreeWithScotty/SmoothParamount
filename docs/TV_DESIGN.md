# Smooth Paramount television design — 0.13.0

Home uses actual Paramount collection contents, rather than a grid of collection-cover images. Its first level consists of a large featured program, a directly reachable Details action, and independently scrolling poster/content rows. Every row keeps its provider title, content IDs and route; See all opens that exact original collection. Rows load around the active selection, retain cached content on failure and offer explicit retry/sign-in actions. No recommendations or featured content are fabricated.

A narrow left navigation rail expands as an overlay when focused. Up/Down chooses a destination, Right/OK enters content, and Left from the first item returns to the rail. The page remains in place under the drawer. The featured area contracts while browsing lower rows so more titles fit on screen. Real poster art has its own uncrowded caption; live content uses wider artwork. Bright outline, scale and elevation distinguish focus.

Title details use a full-width backdrop, large title/logo, readable information and horizontal actions along the lower screen. Left/Right moves those actions. Authentication/profile/settings/player surfaces remain native; existing provider playback and end-credit behavior is retained.

Home retains vertical viewport, each row's horizontal viewport and selection. Opening a title or See all and pressing Back restores the actual caller. Back still reaches the Home drawer and Android launcher without an exit gate. See [the remote map](REMOTE_AND_EPISODES.md) and [Back contract](BACK_NAVIGATION.md).

## Watched labels

- Watched: a completion flag, account progress at the provider’s full runtime, or an actual local completion.
- Watched · replay: previously watched, with an unfinished current playback.
- In progress: a positive position without completed evidence.
- Unwatched: known incomplete state at the beginning.
- Status unavailable: Paramount/local records do not establish a watched flag. A missing history record or zero resume value does not establish completion. Account progress at the actual provider-supplied full runtime does establish completion, as corrected in 0.12.1.

Series cards show the current episode and progress, rather than marking an entire series watched based on one episode. History flags and Keep Watching current-playback completion remain separate. History flags and playback position retain independent timestamps: an older completed viewing can establish prior watched state without replacing a newer replay position. Newer replay progress updates the current position while retaining prior watched evidence. Ambiguous unfinished legacy marks are revalidated from the provider. Imported scalar-only inferred marks from earlier builds are discarded.

Redacted diagnostics include ui_design/discovery_v2, discovery_rail loading outcomes, grid dimensions and aggregate viewing_labels state counts. A build/install or UI review does not prove account history completeness or protected playback. Missing upstream Kodi uploads cannot be reconstructed.

## References

Android's [navigation drawer guidance](https://developer.android.com/design/ui/tv/guides/components/navigation-drawer), [immersive lists](https://developer.android.com/design/ui/tv/guides/components/immersive-list) and [focus system](https://developer.android.com/design/ui/tv/guides/styles/focus-system) inform the native interactions and hierarchy.

## 0.12.0 player and actions

See [PLAYER_CONTROLS.md](PLAYER_CONTROLS.md). The former large player panel is replaced by a slim timeline and circular icon controls with a separate small provider-timed corner card. Pending sync notices are confined to Settings/Diagnostics. Shared blue-gradient actions replace the plain selected buttons on Home, seasons and details. A show now opens seasons before episode details.

## Whole-application design in 0.13.0

[SCREEN_DESIGN.md](SCREEN_DESIGN.md) maps every screen, overlay and state to its current presentation. Seasons, episodes, libraries, search, profiles, settings, account, help, authentication, confirmations and player panels now share the same visual system. The former generic card/table renderers are removed.
