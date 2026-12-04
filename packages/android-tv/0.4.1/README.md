# Smooth Paramount 0.4.1 — development/test package

Kotlin and Jetpack Compose for TV. The screen is a magazine spread: mixed-size artwork tiles, a compact top masthead, and a full-bleed series page. Activation-code sign-in, the US catalog, and Media3/Widevine playback through Paramount+’s own session token are unchanged. On an API 34 TV emulator the app loaded real key art for home, show groups, a movie genre (49 horror titles), Yellowjackets (title logo, season tiles, season 1’s 10 episode thumbnails), live channel logos, a channel guide, sports, collections, and search. The activation screen returned a code and was canceled. No password was entered. Trying to play returned to Welcome with “Sign in to play.”

**Account login and protected playback are not verified.**

This APK is signed with the Android debug certificate because the private preview keystore is not on this machine. It will not update an install signed with the 0.3.0 private key. Uninstall that build first, then install this one.

Main/testing development upload only. No release-branch or public release promotion.
