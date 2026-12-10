# Smooth Paramount 0.5.0 — requested TV features

Native Android TV application, application ID `com.agreewithscotty.smoothparamount`, versionCode 10. Signed with the same original private-preview key as 0.4.4 and 0.4.5 for in-place updates.

The supplied Prime checklist is mapped in [FEATURE_PARITY.md](../../../docs/FEATURE_PARITY.md). Added native remote gestures, hero/preview presentation, 15-second seeking, MediaSession/timeline controls, viewing progress/status, account/PIN UI, retained diagnostics and Save/share. Provider-specific limitations are explicit: cloud My List writes and actual PIN acceptance are not verified on the current TV session. Local saves remain verified separately. Protected seeking/reopening also encountered insufficient HDMI output protection on the current ONN connection; successful protected seek playback is not claimed.

APK, source ZIP and SHA-256 checksums are included. See validation.json for actual checks. No signing keys, account data, codes, tokens, raw private reports or toolchains are packaged. Prior builds are retained. Main/testing only; no public distribution release is authorized.
