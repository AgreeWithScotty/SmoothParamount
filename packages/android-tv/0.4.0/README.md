# Smooth Paramount 0.4.0 — development/test package

Kotlin and Jetpack Compose for TV. Activation-code sign-in, the US catalog, and Media3/Widevine playback through Paramount+’s own session token are implemented. On an API 34 TV emulator the app loaded real home rows, show groups, a full movie genre (49 horror titles), Yellowjackets seasons and season 1’s 10 episodes, live channels, a channel guide, sports, collections, and search. The activation screen returned a code and was canceled. No password was entered.

**Account login and protected playback are not verified.**

This APK is signed with the Android debug certificate because the private preview keystore is not on this machine. It will not update an install signed with the 0.3.0 private key. Uninstall that build first, then install this one.

Main/testing development upload only. No release-branch or public release promotion.
