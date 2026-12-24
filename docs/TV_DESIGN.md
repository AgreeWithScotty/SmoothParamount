# Smooth Paramount television design — 0.10.0

The redesign addresses the compressed thumbnail strip, uniform boxed cards, oversized utility rows and inconsistent account/player surfaces. It is implemented in native Kotlin/Compose; there is no web product or alternate playback path.

## Visual system

- Near-black/navy canvas, electric blue accents, cool white type and mint watched indicators.
- A native mountain and serif Smooth Paramount wordmark, independent of neighboring apps. The existing custom launcher icon/banner are retained.
- Selected provider artwork fills the top-right background and fades behind information. Wide backdrops use landscape cropping; poster-only fallbacks remain fitted. Nothing invents replacement content artwork.
- A compact adaptive header, page context and selected-title area leave the lower screen for a dense four-to-six-column grid. Standard compact-height layout reserves three rows; larger layouts can show up to five.
- Category labels sit over darkened artwork. Title/episode cards have clean captions, saved indicators, provider/local known watched state and remaining time. Unknown state stays blank.
- Focus uses a white outline, a small animated lift and a contrasting caption. Utility/action focus is a light surface with dark text and a blue edge.
- Details place information over a gradient on the left and vertically navigated actions in a separate translucent panel on the right. Authentication and account forms share branded two-column layouts. Profiles retain avatars and clear selection.
- Player controls use the same rounded dark surfaces and high-contrast selected actions. Provider next-episode timing and playback behavior are unchanged.

## Remote behavior and diagnostics

The [existing remote map](REMOTE_AND_EPISODES.md) and [Back contract](BACK_NAVIGATION.md) remain. Navigation uses Left/Right, content is entered with Down/OK, grids use four-way movement, and actions/forms retain vertical order. Responsive column count is also assigned to the navigation model so row movement matches the screen. Parent selection and viewport are preserved. The header's short labels Shows, Live TV and Watching refer to the existing TV, Live and In Progress destinations. Search, Settings and Account remain reachable by scrolling the header.

Redacted runtime events record `ui_design: cinema_v1` and `ui_grid: columns=N rows=N`; they contain no account values. Compilation/installation and visual inspection establish only those outcomes, not account history completeness or protected playback.

## Design references

The visual hierarchy and focus treatment follow Android's [immersive list guidance](https://developer.android.com/design/ui/tv/guides/components/immersive-list) and [focus system](https://developer.android.com/design/ui/tv/guides/styles/focus-system). Service destinations follow Paramount's existing US category model; [the supported-TV overview](https://www.xfinity.com/support/articles/paramount-plus-app) documents its shows, movies, live and account sections.
