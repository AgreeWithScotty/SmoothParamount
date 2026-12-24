# Back navigation — Smooth Paramount 0.14.0

Reviewed December 24, 2026. This is the implementation map for the native Android TV app.

Android's [TV navigation guide](https://developer.android.com/training/tv/get-started/navigation) and [TV navigation design guide](https://developer.android.com/design/ui/tv/guides/foundations/navigation-on-tv) require a predictable previous destination, a fixed start destination and an eventual path to the launcher. The left navigation drawer takes focus when leaving root content. An exit confirmation or navigation loop must not block departure. These rules replace this app's earlier double-Back exit gate.

Paramount's [Android TV help](https://cbsi.my.salesforce-sites.com/CBSi/articles/en_US/Knowledge/PI-How-can-I-stream-Paramount-on-my-Android-TV?categories=&cfs=&data=&popup=false&referer=&template=template_cbssportsfaq) documents sign-in returning to Home and access to audio/caption controls. It does not give a complete screen-by-screen Back contract. The table below describes our implementation using Android's rules; it is not presented as a verbatim Paramount specification. Platform-specific Vizio and PlayStation instructions do not define behavior on the ONN.

| Current screen/state | One Back press |
|---|---|
| On-screen keyboard | Hide the keyboard; keep the current field, screen and unsent input. A later Back leaves that screen. |
| Home category's programs, collection/hub, genre or related-title page | Pop one destination and restore the exact parent list, selected item, loaded pages and viewport. This also applies when the navigation drawer has focus. |
| Series details/seasons | Return to the originating category, search, My List or history page. |
| Series episode/recommendation shelf | Return to the season selector on the same content page, retaining its selected season and each horizontal position. |
| Movie/episode action panel, resume/restart choices | Close the panel and retain the selected program. |
| Playback preparation | Cancel the pending playback request and remain at its calling screen. |
| Player buffering, playing, paused, failed or finished | Close the explicit track picker, focused credits card or visible transport first. With overlays hidden, leave playback, checkpoint/release and return to its calling episode/movie details. |
| Next-episode completion | Leave playback rather than starting the next episode. |
| Provider credits Next episode prompt | Dismiss the small card and keep credits playing full screen. With controls also hidden, the next Back returns to the caller. |
| Live channel guide or live event/program page | Return one destination to its originating channel/category list. In-app live playback returns through its calling title screen. |
| Search results | Return to the search entry page with its typed query and selection. Submitting a replacement search replaces the results destination rather than accumulating duplicate results screens. |
| Root content in Home, TV, Movies, Collections, Live, Sports, My List, In Progress, Search, Settings or Account | Focus the navigation drawer and retain the selected card and viewport. |
| Top menu in a non-Home root section | Return to Home's root menu. |
| Home root menu | Finish the activity and return to Android TV/Google TV. No confirmation and no second timed press. |
| Welcome opened from the launcher | Finish the activity. |
| Welcome opened to sign in from browsing or after a playback/session error | Return to the calling browse/title screen. |
| Activation code | Stop polling, cancel the challenge and return to Welcome. |
| Email sign-in | Cancel pending local sign-in work and return to Welcome. |
| Profile picker opened from Account | Return to Account with its previous selection. |
| Profile picker after sign-in | Continue to Home using the already active profile. |
| Required profile PIN | Cancel verification and return to the picker without switching to the restricted profile. |
| Registration, password recovery, profile editor, account reconnection, subscription/device help or other native form | Cancel pending local work, clear secret fields and restore the screen that opened the form. |
| Delete-profile confirmation | Return to the profile editor; do not delete. Other destructive confirmations return to their calling screen without submitting. |
| Viewing history, manage profiles, subscription, device list, Help or Diagnostics | Return to its parent Settings/Account page with selection and viewport intact. |
| Loading, empty, no-results, restricted/unavailable, offline, retry or expired-session error on a browse page | Follow the same parent path; errors and unfinished network calls do not trap Back. |
| Android document Save or Share chooser | Android dismisses its own UI and returns to Diagnostics. The app does not mark cancellation as transfer success. |

The app currently declares only launcher entry points, not Google TV Live-tab deep links. Android's special `exit_on_back` direct-return requirement applies if that integration is added; it must not be confused with the app's in-app Live section. Offline downloads and transactional checkout are not screens in this TV client.

Each destination has a unique identity and retains its loaded rows, cursor, selected index, status, query and scroll position in memory. Leaving cancels its browse work. Results and failures are applied only to the current destination and request generation, so an old request cannot replace the restored parent. Profile changes/sign-out clear personalized navigation snapshots. Successful account/profile submissions can intentionally reset navigation to the updated account/Home screen.

The production change was assembled as the signed 0.7.1 APK. The existing exit assertions were updated to the new contract; no test suite or new provider playback verification was run for this update.

Home in 0.11.0 contains actual program rows and a featured action. Back from a title closes its details first; Back from See all restores that provider row and its selected card/viewport. At the Home root, Back opens the navigation drawer and the next Back exits. Nested destinations still pop their actual parent even when the drawer has focus.

The normal show path is seasons > episodes > episode details > playback. Back reverses that exact parent path and retains each selection/viewport. The transport dismissal is an active-overlay rule, not an exit-confirmation gate.

## Redesigned-screen navigation — 0.13.1

Each retained destination now stores its own grid column count, so the first directional press after Back uses that screen's layout immediately. Catalogs, utility dashboards, diagnostics and profile galleries scroll the entire selected control into view. Drawer focus does not reset their viewport.

Email, creation and recovery cancellation restores the Welcome action that opened them. PIN cancellation restores the selected protected profile. Failed profile loading offers remote-reachable Retry and Back, with Retry retaining the original caller. Busy account forms keep Cancel reachable. Nested delete confirmation returns to the edited profile and its Continue action without submitting it.

The shared native input host handles keyboard dismissal before leaving the screen, restores remote focus after keyboard/system-window dismissal and activity resume, and gives its Back handler precedence over text-field callbacks. Immersive native window handling retains keyboard insets. Search Back preserves submitted and edited query text. Cancelled authentication, account and playback work cannot install late navigation results.

Player Back reads current recomposed overlay state: tracks, focused provider credits card, transport, then caller. Held Back does not traverse multiple destinations; distinct rapid Back presses are not blocked by a timer. See [navigation regression coverage](NAVIGATION_CHECKS.md).

In 0.14, the numbered season menu is replaced by the integrated content page. Episode details and playback return to the exact episode shelf selection. Back from episode/recommendation focus returns to season selection even when the drawer has focus; Back at the series root or its header actions returns to the originating catalog. Opening a recommended series creates a real child destination; Back restores the original recommendation selection and viewport.
