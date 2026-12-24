# Native television design — 0.13.0

The design is applied through the entire Kotlin/Compose application. `Surfaces.kt` owns type, blue/cyan focus treatment, glass panels, status chips, notices and empty states. `CatalogViews.kt` replaces the old compressed catalog cards and white utility rows. `AuthViews.kt` replaces the former boxed authentication/profile screens. Home, details and compact player chrome use the same palette and actions.

| Screen family | Current presentation |
|---|---|
| Welcome / getting started | Full-width dark blue atmosphere, large brand/type, one column of native sign-in and account actions. |
| Activation code | Matching account layout, clear provider URL and dedicated code surface; native Check, Cancel and New code actions. |
| Email sign-in / create account / recovery | Icon-led fields, cyan focus, selected-field scrolling and matching action buttons. Real provider forms and keyboard handling retained. |
| Parental PIN | Matching protected-account layout and masked native PIN field. |
| Profile selection | Centered horizontal avatar gallery, active outline/name, horizontal remote selection and automatic scrolling. |
| Profile management | Four-column avatar gallery with native edit/create actions. |
| Home | Existing provider-backed spotlight and horizontal poster rows; cyan card focus and blue navigation drawer now match the rest of the app. |
| Categories / collections / genres | Artwork-led collection cards with large labels, backdrop and selected title context. |
| Series / seasons | Provider seasons appear first, with dedicated numbered season cards, real counts and series artwork/logo. About, related and save actions remain reachable. |
| Season episodes / viewing history / Keep Watching | Two-column wide episode cards: thumbnail, season/episode, title, watched/replay badge, elapsed/remaining information and thin progress. |
| Movies / My List / related titles | Responsive poster library, up to seven columns and two complete rows at the standard 960x540 logical TV size; separate captions and actual account state. |
| Search | Native search field and adjacent Search action above the same poster results grid. Query/button/result navigation follows visible spatial positions. |
| Movie / episode / series details | Full backdrop/logo, shared status chips and blue horizontal actions. Long descriptions scroll with Up/Down while actions remain at the bottom. |
| Live channels / sports / programme guide | Wide live collection cards and programme rows with real provider text/times and LIVE chips. No invented schedule or stream. |
| Settings / account / subscription / devices / help | Two-column icon dashboard; focused item details remain readable in the left column. Real on/off preferences have matching switch indicators. |
| Diagnostics | Styled event list, selected event detail and matching export/share actions; the complete redacted report remains retained and exportable. |
| Information / account confirmations | Shared branded dialog surface with complete explanatory text and native actions. |
| Player / next episode / finished / tracks / error | Existing compact native icon transport; next/end, track and retry panels now use the same shared glass surface and action styling. Provider credits/next behavior is unchanged. |

## States and navigation

Loading uses matching catalog skeletons and a small header indication. Empty libraries/history and no search results have a dedicated icon, heading and explanation. Network/retry, sign-in expired and restricted-content entries use the same action surfaces. Notices stay within their screen; progress-sync notices are still excluded from video.

Grid columns are shared with the model's remote navigation. Settings/account/help use two columns; profile management uses four; diagnostics remains a vertical list. Search treats the query and Search action as its own row above the results. Initial profile selection uses Left/Right, matching the visible avatar row. Back continues to dismiss the active keyboard/overlay, restore the actual parent selection/viewport and eventually return to the launcher.

`DesignPreviewActivity` and its synthetic fixtures exist only in debug source. They create no provider client, account, media player, stream or DRM session. Release packaging excludes both debug preview activities. No provider/account screenshots or private watched data are included in the source/package.

Android's [immersive list](https://developer.android.com/design/ui/tv/guides/components/immersive-list), [focus system](https://developer.android.com/design/ui/tv/guides/styles/focus-system) and [TV navigation](https://developer.android.com/training/tv/get-started/navigation) guidance inform the hierarchy, contrast, focus and spatial remote behavior.
