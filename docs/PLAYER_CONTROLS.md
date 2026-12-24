# Compact playback controls — 0.12.0

The reported UI used a full-width vertical action panel, while a background progress-save notice could keep that panel visible over normal playback. Both display behaviors are removed. No sync notice is rendered by PlayerScreen; pending sync remains available in Settings and in the complete redacted diagnostics. Completion/progress saves and pending retries continue.

## Transport

- Compact play/pause, 10-second rewind/forward, provider-next and caption icons sit below a thin timeline over a fading bottom scrim. The title is a separate small line at the top. There is no permanent Paused text or Close row.
- Center with hidden controls pauses/resumes immediately. Up/Down reveals information without pausing. Hidden Left/Right seeks ten seconds and focuses the timeline.
- Timeline Left/Right seeks; holding increases the step to 30/60 seconds with repeat throttling. Down moves to transport. Transport Left/Right moves between icon buttons, Up returns to the timeline and Center performs the selected action. Live playback does not seek or focus an invisible timeline.
- Controls disappear after four seconds without input even when paused. Caption/audio selection keeps its explicit narrow right-hand panel open until a choice or Back. Media hardware buttons remain available while choosing tracks.
- Back dismisses the active track picker, focused credits card or transport overlay before exiting playback to its actual caller. An actual playback error retains compact Retry/Back controls. Brief buffering uses a delayed small spinner.

## Next episode

The credits cue and selected next content ID still come from Paramount. The cue reveals a 286dp-wide lower-right card with a thumbnail/title, Next episode and Watch credits. It does not force open the transport or replace/shrink the video. Back/Watch credits dismisses the card while credits continue. When transport is open, its focus is retained and the card is deferred until transport hides. The directional focus zones can switch to the card without stacking both overlays.

At actual completion, enabled Autoplay advances to the supplied next episode. With Autoplay off or lookup failure, a small corner card offers Next/Retry next, Replay and Back. Late metadata preserves the selected action by identity. No fabricated end cue, successor or countdown is added. A handoff at the supplied credits cue retains its completed checkpoint during player disposal.

## Season-first flow and styling

Short-selecting a show from Home, Search, My List or another catalog opens the seasons page. Season rows are first in both cached and fresh responses, followed by About/Save/related options. Selecting a season opens episodes, and selecting an episode opens its native detail/splash page before playback. Long-OK title actions and the dedicated Media Play shortcut remain explicit shortcuts.

Home, season and detail/authentication actions share blue gradients, cyan edges, small animated elevation and clear focus. The circular transport controls keep compact white icon conventions.

## References and verification limits

The transport follows [Android TV playback controls](https://developer.android.com/training/tv/playback/controls). The [Paramount player overview](https://tech.yahoo.com/streaming/articles/paramount-154924966.html) describes ten-second seek controls and captions, and the [Paramount interface review](https://thestreamable.com/paramount-plus-user-interface-review) documents Next episode/Watch credits. Platform layouts vary; no pixel-identical claim is made.

The signed build and silent native layout preview establish compilation/rendering only. The preview has no catalog, account, player, stream or DRM access and is debug-only. This UI change does not establish cloud completion recovery or protected playback. Historical SlyGuy recovery remains dependent on the actual Kodi watched database as documented in [COMPLETION_SYNC.md](COMPLETION_SYNC.md).
