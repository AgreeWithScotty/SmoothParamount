# Paramount+ service

US catalog and account client for Android TV. The app calls Paramount+’s own `apps-api` on `www.paramountplus.com` and, for playhead beacons only, `sparrow.paramountplus.com`. Playback uses the manifest and Widevine license returned for the selected content id. The client does not build a CDN URL, does not call `link.theplatform.com`, and does not change the Widevine security level.

Checked against the public apps-api on 2026-12-04 with no account. Anonymous configuration, movie genres, movie pages, show groups, a series, its seasons, its episodes, home rows, search, live channels, and a channel’s listings returned HTTP 200. Login status returned `isLoggedIn: false`. Continue watching returned the service’s not-logged-in object. Protected playback was not requested.

## Regions and the application identifier

`GET /apps-api/v2.0/androidphone/app/status.json` returns `appVersion.clientRegion`, `availableInRegion`, `appConfig`, and `localesSupport`. This app stays on the US host and refuses the catalog when the status says the region is not the US. The default locale is the entry flagged `isDefaultLanguage` (currently `en-us`).

Every apps-api request sends `locale` and `at`. `at` is the public application identifier already used by the 0.3.0 client. It is not an account credential and is not written to diagnostics.

`appConfig` also reports product flags the screens follow when they are true for the US: `user_profiles`, `brands_enabled`, `sports_hub_enabled`. Live TV is present as the channels document below. There is no separate sports catalog route; Sports is assembled from the Sports show group, the Sports movie genre, sports-named live channels, and home rows whose model is `schedule`.

## Auth

Prefer the TV activation code.

1. `POST /apps-api/v2.0/androidtv/ott/auth/code.json` with form `deviceId`. A successful body contains `activationCode`, `deviceToken`, `retryInterval` (milliseconds), and `retryDuration` (milliseconds). The code is shown in the app and is not logged.
2. The person opens `https://www.paramountplus.com/androidtv` and enters the code.
3. `POST /apps-api/v2.0/androidtv/ott/auth/status.json` with `deviceId`, `activationCode`, and `deviceToken`. `success: false` means keep waiting. `regenerateCode: true` means the code expired. `success: true` continues to account status.

Email is the explicit alternative: `POST /apps-api/v2.0/androidtv/auth/login.json` with `j_username`, `j_password`, and `deviceId`. The password is not stored.

Account proof is `GET /apps-api/v3.0/androidtv/login/status.json`. A signed-in body has `activeProfile.id` and `accountProfiles[]` (`id`, `name`, `userId`, `referenceProfileId`). Anything else is not a login. Anonymous status is `isLoggedIn: false`.

Profile switch: `POST /apps-api/v2.0/androidtv/user/account/profile/switch/{id}.json`, then status is read again.

Cookies from those calls are the session. They are stored with Android Keystore AES-GCM and are not sent to artwork or media hosts. Sign-out drops them. The device id (16 hex characters) is kept so the next code is for the same device record.

## Content types

| Kind | Where it comes from | What an OK press does |
|---|---|---|
| Movie | `movies.json` `movies[].movieContent`, trending `content`, search `term_type=movie` | Play, after sign-in |
| Series | Show group items, search `term_type=show`, related shows | Open the series |
| Season | `video/season/availability.json` `itemList` | Open that season’s episodes |
| Episode | `videos/section/{id}.json` `sectionItems.itemList` | Play, after sign-in |
| Collection | Home configurator row, or a hub inside a promotion | Open the row or hub |
| Hub section | `hub/{slug}.json` items whose `entityType` is `videoConfig` | Open that section’s videos |
| Live channel | `live/channels.json` | Open the channel’s listings |
| Listing | `live/channels/{slug}/listings.json` or a channel’s `currentListing` | Play, after sign-in |
| Profile | `accountProfiles` | Switch profile |

Show groups observed without an account: All Shows, Originals, Dramas, Sports, Comedies, Reality, Kids, Sci-Fi, Young Adult, Classics, Docuseries, Music & Specials, News, Showtime. Movie genres: Popular, Music & Specials, Sci-Fi & Fantasy, Romance, Documentary, Kids & Family, Sports, Action & Adventure, Crime, Comedy, Drama, Horror, Thriller, Showtime, plus an A–Z row for the unfiltered movie list.

A series menu (`shows/{id}/menu.json`) links episodes (`videoConfigUniqueName`, often `SHOW_LANDING_EPISODES`), extras/clips, related shows (`page_type=related_shows`), and about text. Season rows are requested only when the episode section has `display_seasons` and a section type containing “episode”. Empty seasons (`totalCount` < 1) are dropped. Seasons are shown in ascending order. Clips and other non-season sections open as one episode-style list with no season filter.

## Endpoints

All paths below are under `https://www.paramountplus.com/apps-api` unless noted. Query values are appended by the client; ids in the path are restricted to letters, digits, and `_. :-`.

| Purpose | Method and path |
|---|---|
| Configuration | `GET /v2.0/androidphone/app/status.json` |
| Activation code | `POST /v2.0/androidtv/ott/auth/code.json` |
| Activation poll | `POST /v2.0/androidtv/ott/auth/status.json` |
| Email login | `POST /v2.0/androidtv/auth/login.json` |
| Account status | `GET /v3.0/androidtv/login/status.json` |
| Switch profile | `POST /v2.0/androidtv/user/account/profile/switch/{id}.json` |
| Home rows | `GET /v3.0/androidphone/home/configurator.json` |
| Open a home row | `GET /v3.0/androidphone` + the row’s `apiBaseUrl`, plus that row’s `apiParams` |
| Movie genres | `GET /v3.0/androidphone/movies/genre.json` |
| Movies | `GET /v3.0/androidphone/movies.json` |
| Popular movies | `GET /v3.0/androidphone/movies/trending.json` |
| Show groups | `GET /v2.0/androidphone/shows/groups.json` |
| Shows in a group | `GET /v2.0/androidphone/shows/group/{id}.json` |
| Series | `GET /v3.0/androidphone/shows/{id}.json` |
| Series menu | `GET /v3.0/androidphone/shows/{id}/menu.json` |
| Episode sections | `GET /v2.0/androidphone/shows/{id}/videos/config/{name}.json` |
| Seasons | `GET /v3.0/androidphone/shows/{id}/video/season/availability.json` |
| Episodes | `GET /v2.0/androidphone/videos/section/{sectionId}.json` |
| Related | `GET /v2.0/androidphone/shows/{id}/related/shows.json` |
| Search | `GET /v3.0/androidphone/contentsearch/search.json` |
| Hub | `GET /v3.0/androidphone/hub/{slug}.json` |
| Hub videos | `GET /v3.0/androidphone/hub/videoConfig/{id}.json` |
| IP | `GET https://www.paramountplus.com/apps/user/ip.json` |
| DMA | `GET /v3.0/androidphone/dma.json` |
| Live channels | `GET /v3.0/androidphone/live/channels.json` |
| Listings | `GET /v3.0/androidphone/live/channels/{slug}/listings.json` |
| Resume point | `GET /v3.0/androidphone/video/streams.json?contentId=` |
| Playback session | `GET /v3.1/androidphone/irdeto-control/session-token.json?contentId=` |
| Continue watching | `GET /v3.1/androidphone/home/configurator/keepwatching.json` |
| Playhead beacon | `GET https://sparrow.paramountplus.com/streamer/v1.0/ingest/beacon.json` |

Home rows that need `userId` (personalized carousels) return a rejection while signed out. The screen says to sign in. Promotions, hubs, show groups, movies, search, and live listings do not.

My List combines the encrypted per-profile shelf with the native Android TV watchlist. Reads use GET /v3.1/androidtv/user/watchlist.json with userId/start/rows, falling back to v3.0 only on 404/405. Add uses POST watchlist/add.json with movieContentId, showId or channelSlug. Remove uses POST /v3.1/androidtv/user/watchlist/remove.json with watchListUUID from the typed movie/show/channel exists route. Writes are confirmed by a fresh list read. Pending changes survive offline use and are retried on My List refresh; profile changes discard stale callbacks. Continue watching reads that shelf and, once signed in, also reads `keepwatching.json`. An unrecognized keep-watching body is shown as a failure row instead of being dropped.

## Pagination

Offsets only move forward. A walk stops when the next offset reaches `total`, or when the service sends no `total` and a page is shorter than requested. An empty page before `total` fails with `PAGINATION_SHORT`. More than 80 pages fails with `PAGINATION_CAP`. Repeated content ids in a movie or episode walk fail with `PAGINATION_REPEAT`.

| List | Request | Total field | Step |
|---|---|---|---|
| Movies | `start`, `rows` (40). `genre` is omitted for A–Z. Popular is the trending document, one response. | `numFound` | `movies.length` |
| Home rows | `start`, `rows` (40), plus `minProximity`, `minCarouselItems`, `maxCarouselItems` | `total` | `config.length` |
| Episodes | `begin`, `rows` (40). A season adds `seasonNum` and `params=seasonNum=` | `sectionItems.itemCount` | `itemList.length` |
| Live channels | `start`, `rows` (50), `dma` when the IP’s DMA row has `stationId` | `total` | `channels.length` |
| Listings | `start`, `rows` (25) | `total` | `listing.length` |
| Show group | One response. If `totalShowGroupCount` is greater than the parsed shows, the load fails instead of truncating. | `totalShowGroupCount` | the one payload |
| Hub videos | `carousel` on the videoConfig document. If `itemCount` is larger than that carousel, the load fails. | section `itemCount` | one payload |

`rows` on a movie is the raw service row count, not the number of playable titles. A wrapper without `movieContent` is skipped and the offset still advances, so the walk reaches `numFound` without inventing titles.

## Playback

Sign-in is required before a session is requested.

`GET /v3.1/androidphone/irdeto-control/session-token.json?contentId=` must return an `https` `streamingUrl`. `url` is the license endpoint and `ls_session` is the license token. The license is used only when it is an `https` URL whose path contains `widevine` and the token is present. Any other non-empty license type fails with `UNSUPPORTED_RETURNED_DRM`. The token is sent as `Authorization: Bearer` only to that manifest host or that license host. Account cookies are not attached. A license redirect onto another host fails.

For a live channel, an `https` `tokenDetails.playback_url` on the DMA row referenced by the channel is used as the manifest with no Widevine license, because that is the regional URL the channels call returned. It is kept in memory for the playback request and is not written into the row, the shelf, or diagnostics.

Resume asks `video/streams.json` for `mediaTime` (seconds) and seeks there. If that call fails, the on-device position is used and the failure is logged. “Play” from the inspector starts at 0. “Resume” uses the fresh service position unless a local checkpoint is still awaiting cloud confirmation. Completion and prior watched marks remain encrypted per profile.

After real playback advances, the app writes the position locally and sends the playhead beacon with `contentid`, `userid`, `profileid`, and `medtime` in seconds. A beacon failure is logged and does not rewind the local mark. Live playback is not written as a resume point.

DASH (`.mpd`) and HLS are both handed to Media3. Subtitles and audio are the tracks Media3 reports after the manifest loads. Choosing one sets a normal `TrackSelectionOverride`. Nothing in that path extracts keys or changes security level.

## Artwork

Poster and thumbnail URLs are either an `https` thumbnail from the title or `https://www.paramountplus.com/thumbnails/photos/w400/` (poster) or `w800/` (landscape) plus a `files/…` asset path. The image request allows only `paramountplus.com`, `*.cbsig.net`, and `*.paramount.tech`, follows provider-returned HTTPS redirects without credentials, and sends no cookies. The screen asks for one page, then the next offset when focus nears the end. It does not walk a whole genre, guide, or home document before the first tile is drawn.

## What is not in this client

Account creation, password recovery and profile management have native forms. Billing changes and device-security email flows complete through Paramount+ on another device. Downloads are not supported on this Android TV client. MVPD (TV-provider) login is not implemented. There is no offline download and no purchase flow.

## ONN device provisioning and progress (0.4.4)

Media3's provisioning request is handled independently from content licenses. The device CDM supplies its provisioning URL; that request gets an empty authorization token and normal HTTPS validation. Content-license traffic remains scoped to the returned license origin. This fixes the ONN's provisioning request being rejected as a changed license origin. Progress beacons snapshot the active profile and run on a serialized background worker, including the final mark; they never perform network I/O on the player thread.

## Activation timing correction (0.4.5)

The TV code response reports milliseconds, as in the published protocol reference. The previous conversion clamped a returned 5000ms interval to 30 and then multiplied by 1000, producing a 30-second wait. The client now retains milliseconds, polls at the returned interval, supports immediate Check now, and retries temporary failures until the returned expiry. Back exits from root screens rather than trapping the user.

## Real account/device check — December 6, 2026

On the physical onn. 4K Plus Streaming (Android 14), activation polling returned activated and account status returned an authenticated profile. After process restart, stored cookies were accepted by fresh account status. One Mile: Chapter Two produced a provider playback plan, accepted Widevine keys, first frame and advancing playback. Progress sync and the resume-position route returned HTTP 200; resumed playback received keys and rendered a frame. These results establish this account/device/title path, not every service feature. No account identifiers, credentials or media URLs are in the report.

## First-party account and library operations in 0.6.0

The published provider GraphQL contracts use `/api/tn/app-shell/graphql/` for profile/PIN operations, password recovery, subscription details and signed-in devices. Identity sign-in and account registration use `/api/tn/signup/graphql/`. The native client forwards only cookies belonging to the same first-party host; native auth cookies scoped under `/apps-api` are available to that provider GraphQL transport. No cookies go to media/artwork hosts, and there is no anonymous website-context initialization or separate cloud-profile gate.

Operations implemented: `IdentityLogin` with published `SignIn` alternative, `IdentityRegister` with published `SignUp` alternative, `SendForgotPasswordLink`, `createProfile`, `updateProfile`, `deleteProfile`, `isValidParentalControlPIN`, `GetUserSubscription`, `SignedInDevices`, and `signOutAllDevicesSendEmail`. Native account status is retained as account/session authority. Passwords, PINs and registration fields are transient and cleared after use.

The retained session refreshes through the existing native profile-switch/status contract. Progress confirmation reads survive unrelated catalog cancellation. The native video surface is established before preparation; media decoding, licensing and output protection remain native platform/provider operations.

## Native cross-device viewing in 0.9.0

The prior scalar-position limitation is superseded by native account history (/v3.0/androidtv/video/streams/history.json), per-series history (/v3.0/androidtv/video/show/{showId}/streams/history.json), Keep Watching (/v3.1/androidtv/video/keepwatching/watch-history.json) and continuous-play nextEpisode. The provider returns hasWatched, current/next CAN models, medTime and timestamps. endCreditsChapterTime supplies the pre-end prompt cue. These calls use the existing native profile session and no-cache reads. See [ACCOUNT_VIEWING.md](ACCOUNT_VIEWING.md) for the complete contract and behavior.
