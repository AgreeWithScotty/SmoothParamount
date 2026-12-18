# Smooth Paramount 0.8.0 — Android TV

Install `SmoothParamount-0.8.0-remote-episodes.apk`. Package `com.agreewithscotty.smoothparamount`, versionCode 14, original private-preview signing key for in-place upgrades.

Remote navigation uses predictable single-step repeats, bounded grid edges, a scrolling section menu, explicit focus borders and native keyboard ownership. Media controls work through the track picker, long choices scroll, and held seeking preserves pause state.

Next-episode continuation validates the actual season and carries its source context across season boundaries. Player state resets for every episode; autoplay has a cancellable countdown and actionable queue errors. Cards show watched/in-progress labels, percentage and time left, while series identify their current or last-watched episode. Playback/details show elapsed, total and remaining time. Completion survives later pause/stop callbacks and rewatches retain watched history per profile.

See the [remote and episode behavior map](../../../docs/REMOTE_AND_EPISODES.md). Matching source, build information and SHA-256 checksums are included. Source and signed build go to main/testing; older builds remain available.
