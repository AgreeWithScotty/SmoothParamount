# Smooth Paramount 0.4.5 — activation and Back correction

Fixes provider activation timings being treated as seconds instead of milliseconds. A returned 5000ms polling interval now means five seconds, with the returned expiry retained. The activation screen has Check now, Cancel and Get a new code. Transient polling failures retry and report their status. Redacted diagnostics retain the full session and also go to Android logcat.

Back cancels activation or a nested panel, then exits from Welcome or the top-level navigation. Physical ONN remote-key tests exercise cancellation and actual Activity destruction; they do not merely call the model's Back method.

Signed with the same private-preview key as 0.4.4, so it updates in place without clearing app data. See validation.json for device, account and playback evidence. Provider timing tests and fake account tests do not establish successful real account activation.

Real account activation and protected playback are now verified on the ONN: authenticated account response, restored account after process restart, Widevine keys loaded, first frame, advancing playback, HTTP 200 progress sync, pause/play, track-panel Back and saved resume. The exact evidence and scope are in validation.json.
