# Smooth Paramount Android TV

- User explicitly requires a native Android television application. Screens are Kotlin and Jetpack Compose for TV (`androidx.tv`), with remote focus. Do not reintroduce WebView, HTML/JavaScript/CSS app screens, browser playback, or official-app playback handoff. Deliver the installable APK directly in chat; GitHub is the source/test package destination, not the product UI.

- User requires an actual streaming app: implement in-app account sign-in, live provider browsing and native protected playback. Do not stop at a browsing prototype or use an official-app handoff as its replacement.
- User clarified: only the GitHub upload rules are shared with the neighboring Android apps. Do not import their service-specific UI, navigation, styling, loading-text or product behavior rules. Paramount keeps its own design. Root privacy/diagnostics/current-version preferences apply independently. Keep neighboring app source and the Disney arc untouched.
- Repository: AgreeWithScotty/SmoothParamount. User authorizes source and signed test APK uploads to main and the existing testing branch, including while the repository is public. Never update release, create distribution releases, dispatch publication workflows or alter public Pages under this authorization.
- Preserve the repository's application ID com.agreewithscotty.smoothparamount and the local private signing key. Never upload signing material, account sessions, passwords, activation codes, tokens, cookies, private reports or downloaded toolchains.
- Use actual selected provider content IDs and returned manifests/licenses. No guessed stream URLs, silent source/title fallback, key extraction, DRM changes or security-level downgrade.
- Account verification requires an authenticated account response. Protected playback verification requires actual granted DRM/first-frame/playing evidence. Anonymous config, device-code creation, compilation and UI checks establish neither.
- Keep diagnostic reports complete, accessible and redacted, including request stage/attempt/operation, timings/status/redirect structure, parser structure, server errors and exception locations. Log explicit outcomes and logging failures.
- Do not ask for passwords or verification codes in chat. Enter them only in the app/provider sign-in UI. Keep account values out of snapshots and uploads.
- Implement appropriate Paramount TV remote navigation and cancellation. Preserve parent-screen selection and make errors actionable; do not infer Disney-specific product rules.
