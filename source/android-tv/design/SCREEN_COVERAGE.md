# Native client screen map — 0.3.0

0.4.0 replaces this map. The current screens, focus, and remote keys are in `/docs/SPEC.md`. The notes below are the 0.3.0 record.

Every screen is native Android UI with TV remote controls. WebView and web screen assets have been removed. Implemented code is distinct from verified authenticated service success.

| Screen | Implementation |
|---|---|
| Welcome | Sign-in landing, Help and complete diagnostics |
| Sign in | Native TV activation polling or native email/password |
| Create account / recovery / verification | Official provider pages; no invented credential operations |
| Profile selection | Authenticated account profiles and provider switching |
| Profile creation / management | Official account page; native creation/deletion not established |
| Home | Actual home collections and returned items |
| Browse / categories | Provider show groups, movie list and returned collections |
| Search | Native service search and actual empty/results state |
| Movie details | Real metadata, selected-content Watch/Resume, local save |
| Series / seasons | Returned show/menu sections and season availability |
| Episodes | Provider section and season references; selected content ID |
| Video player | Native Media3 HLS/DASH and normal Android Widevine |
| Continue Watching | Real player-derived local history; resume uses service position |
| My List | Encrypted local list per account profile; service list sync not claimed |
| Account / subscription / devices | Official account page |
| Settings / Help | Real track controls, report viewer/copy/export, support/recovery |
| Live TV / events | Actual regional response and current listings, selected returned source |
| Full future EPG grid | Not implemented; no invented times |
| Downloads / checkout | Not implemented; no unsupported TV features inferred |

Audio/subtitle controls reflect actual player tracks. Playback finished comes from native STATE_ENDED; no fake next-episode countdown. Profile restrictions and entitlement errors come from the service. Actual service requests expose pending/network/parser/error states with retry/report access. Empty library/history and no-results states use actual local/provider data, never seeded progress. Local save toggles and sign-out are explicit.

Account login, authenticated browsing and granted Widevine/first-frame/playing on physical Android TV remain unverified. Exact signed-app bootstrap outcome is in the release report. Source implementation and compilation do not establish those outcomes.
