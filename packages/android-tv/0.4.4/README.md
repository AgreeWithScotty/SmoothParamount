# Smooth Paramount 0.4.4 — ONN test build

Native Android TV APK, versionCode 8, signed with the original local private-preview key. Installed on the physical onn. 4K Plus Streaming (Android 14).

Fixes Widevine device provisioning being rejected as a changed license origin, progress beacons blocking/crashing the player thread, activation canceling its own profile request, player Back handling, persistent playback controls, and saved-series navigation. Adds a remote-operated title details panel for Play, Resume and Save, subtitle-off selection, playback retry, periodic progress and background pause.

The 0.4.2/0.4.3 Cursor debug certificate differs from this private-preview key. Replacing those installations requires removing their local data. The user approved that replacement on the test ONN. Preserve this private key for later in-place updates; it is excluded from the repository.

See validation.json for the current device verification result. Catalog/UI tests and successful device provisioning alone do not establish account or protected playback success.
