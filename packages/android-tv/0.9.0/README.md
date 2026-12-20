# Smooth Paramount 0.9.0 — Android TV

Install `SmoothParamount-0.9.0-account-viewing.apk`. Package `com.agreewithscotty.smoothparamount`, versionCode 15, original signing key for in-place upgrades.

This build imports Paramount account and per-series watched history, current episodes and supplied next-episode models. Account snapshots remain encrypted per profile, separate from pending local playback checkpoints. Account refresh runs on restoration/resume, history/series views and Refresh Paramount+ history.

Next selection uses Paramount’s continuous-play nextVideo response. The provider endCreditsChapterTime reveals Next episode and Watch credits before the end; no arbitrary timing fallback is added. Enabled Autoplay starts the returned next episode at actual completion. The former custom completion countdown and inferred queue are removed.

See [ACCOUNT_VIEWING.md](../../../docs/ACCOUNT_VIEWING.md). Matching source, build information and SHA-256 checksums are included. Source and signed APK go to main/testing; older builds are retained.
