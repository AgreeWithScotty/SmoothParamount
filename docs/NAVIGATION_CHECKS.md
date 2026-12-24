# Redesigned-screen remote navigation — 0.14.0

The focused instrumentation class is `RedesignedRemoteNavigationTest`. It uses the production `TvNavigationHost`, Android remote key events and Android's Back dispatcher. Its catalog/account implementation is synthetic, with no provider client, credentials or media URLs. The keyboard case waits for Android's actual IME window and native animation/accessibility idle before dismissing it. Floating IME closure is observed from the activity window, including when the app layout does not resize.

| Coverage | Assertions |
|---|---|
| Settings and Account dashboards; poster libraries; In Progress; Live/Sports | Up/Down follows the screen's column count; Left/Right stays in its row; edges stay bounded; Left enters the drawer; Right restores selection. Selected controls remain fully inside the viewport through long lists. |
| Subscription, Devices, Help, History, Manage profiles, live programme guide and Diagnostics | Their grids/gallery/event list scroll to the selected control; Back restores the actual Settings parent and its two-column stride immediately. |
| Catalog > series/seasons > episodes > details | Exact parent selections survive Back, including a pop while the navigation drawer has focus; returning to the season selector restores its tab and horizontal offset; returning to the poster library restores its selected card. Detail actions move horizontally; information scrolling retains the chosen action. |
| Search | The field/Search header and results use spatial transitions; replacement searches and Back preserve the latest edited query; root content returns through its drawer and Home to the launcher callback. |
| Email, activation, registration and recovery | Back dismisses the native keyboard before leaving the screen; a later Back returns to the exact Welcome action. Code polling is cancelled. |
| Profile picker, retry and parental PIN | Retry and Back are remote reachable after a failed load; retry retains its original caller; PIN Back selects the same restricted profile; picker Back returns to Settings. A long horizontal gallery scrolls its selection fully into view. |
| Profile editor and delete confirmation | Back keeps the edited nonsecret name and original Continue selection; deletion is not submitted. |
| Busy account form | Cancel remains reachable and cancels local work; a deliberately late noncancellable result cannot replace the caller. Long registration forms reveal their actions and Cancel; option fields use Left/Right. |
| Changing actions and rapid input | An OK release cannot activate a substituted target. Distinct rapid Back presses traverse parents without a timing gate; held Back repeat events do not exit multiple levels. |
| Pending playback | Back cancels preparation and retains the calling details; a deliberately late synthetic plan cannot reopen playback. |
| Empty library, offline/retry, restricted, expired-session and no-results states | Directional input stays bounded and Back remains available; search controls and query are retained. |
| Player error and overlay dismissal | Native failed-player actions accept the remote and return to the caller. Current recomposed credits state is used by Back; track picker, transport, finished/error and caller precedence are checked without loading media. Handled player key pairs are contained; Back and volume remain system keys. |

Run on the isolated emulator using the debug application and debug Android-test APK. The release retains the original application ID and signing certificate; debug preview activities and synthetic catalogs are excluded from the release APK. Build, lint, device-update and test results for the delivered package are recorded in its build information. These checks establish navigation behavior; they do not replay provider media or modify account viewing history.

Result: all 16 focused instrumentation checks passed on the isolated API 36 emulator. The final release/debug/test APK builds and release lint passed.

The signed 0.14.0 update was installed in place on the authorized ONN. Native viewing history was reached and Back returned through the drawer/Home to the launcher. No provider media was started.

The 0.14 checks also cover compact season tabs, My List/About header actions, actual recommendation destinations, late season-result rejection and inline retry. A provider-supplied nonadjacent next episode selects its real season and row. Episode images, synopsis and facts survive sparse history refresh, replay checkpoint and cache reload. Catalog tests passed: 32 total (29 executed, three opt-in checks skipped), including episode-art, numeric-air-date and recommendation parser regressions.

The actual ONN series view was also inspected with provider artwork and metadata. Distinct episode stills, readable date/rating values and the first-party recommendation poster row were observed without creating a media session.
