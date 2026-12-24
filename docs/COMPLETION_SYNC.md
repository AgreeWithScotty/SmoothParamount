# Completion reporting and SlyGuy recovery

## Native app correction — 0.11.1

The former native uploader sent the current player position even on a genuine playback-ended event. It also treated a resume position within 15 seconds of the submitted position as confirmation, which proved position storage rather than completion.

The player now retains its observed total duration while playing. A genuine end reports that full duration, without guessing a near-end percentage or changing the provider end-credit prompt. The uploader requires Sparrow success=true, checks native history or Keep Watching for a real completion flag, and records each bounded confirmation attempt. Unconfirmed local completions remain pending in the encrypted shelf and retry on the next launch. Confirmation refreshes the active account history. A profile change cancels a queued write before submission.

This code change does not establish that the user's earlier SlyGuy episodes are account-complete. No protected playback or historical Kodi recovery is claimed by compilation or installation.

## Maintainer source evidence

The current [SlyGuy repository metadata](https://slyguy.uk/.repo/repository.slyguy/addons.xml) was checked for this task: Paramount 0.9.24 and Common 0.87.11. The current Common player caches duration before playback ends and substitutes that value when Kodi returns zero/a short final position. The Paramount add-on uses an interval progress callback and a Sparrow update_playhead request. Its callback ignores the returned success boolean; enabling sync alone does not migrate past Kodi watched marks. These facts concern the retrieved current source, not an inspected version on the user's Kodi installation.

## Historical recovery

A separate local-only recovery package is prepared outside this repository. It reads existing Kodi playCount>0 records, filters exact SlyGuy content IDs and an explicit matching Paramount profile, obtains the provider's actual episode metadata/duration, submits the existing progress operation, and requires a real watched flag on read-back. It does not start playback, edit Kodi's watched database, invent episodes from a series position, or copy account credentials. It also checks/retries rejected SlyGuy progress saves.

Recovery has not been run on the user's Kodi installation. The authorized ONN data directories do not contain the SlyGuy add-on, and this PC's Kodi databases contain no Paramount watched records. The actual Kodi device/address is required to retrieve the earlier evidence and perform account-confirmed backfill. Local recovery packages are not published to GitHub under Android upload authorization.

## Read-back and labels — 0.12.1

Completion imports and uploader confirmation now also accept account progress at the exact provider-supplied video runtime. A false/missing watched flag does not erase an earlier watched viewing. Same-timestamp Keep Watching cursors cannot turn completed history into a replay. Missing video runtimes are resolved using matching provider metadata. Partial/zero positions alone are not reclassified as completed. Newer partial playbacks retain lifetime watched status while showing rewatch progress. Mark watched on the selected episode offers an explicit correction and queues normal profile-scoped sync. These changes do not reconstruct records absent from both the account and the TV.

Offline startup also retains the encrypted active profile's shelf instead of displaying the empty device shelf. Background local writes retain imported session cookies until explicit sign-out/authentication rejection. Foreground/resume account synchronization retries restoration, and a successful history refresh retries pending completions without duplicating an in-flight completion for the same profile/content.
