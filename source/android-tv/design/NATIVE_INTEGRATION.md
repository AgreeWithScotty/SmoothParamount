# Native Android TV interface — 0.3.0

The user explicitly requires an Android television application. Every product screen now uses Android Views, native focus/navigation, inputs and dialogs. The application has no WebView, JavaScript bridge or HTML/JavaScript/CSS screen assets. It does not open a browser or another app for playback. Help/billing/recovery instructions are native dialogs; device activation can still be completed on a phone/computer or the user can choose the native email/password form.

The account client, encrypted session format, application ID, signing key and native Media3 player are preserved. The signed 0.2.0 APK is the upgrade baseline. A real in-place 0.2.0-to-0.3.0 install and surviving diagnostic history are checked on the isolated Android TV emulator. UI hierarchy inspection verifies actual Android Button/EditText/TextView widgets and absence of web widgets. This is actual app verification, not a browser preview.

Native artwork loading keeps the selected title reference/tag, validates HTTPS and provider image origins, never sends account cookies and logs real status/decode errors. Remote Back restores parent documents, focused reference and scroll; returning from the player restores the title controls. No source/title fallback or DRM security changes were made.

## Preserved provider contract

The user rejected a browsing-only prototype. Version 0.2.0 implements account/catalog/media code rather than an official-app handoff. Only GitHub upload rules are shared with the other Android apps; their UI directives do not apply.

Reference: https://github.com/matthuisman/slyguy.addons/tree/master/slyguy.paramount.plus — newest checked published archive 0.9.21. The primary archive directory returned 404. `evidence/provider-reference.json` records the exact source and hash. The public application identifier in the protocol is not an account credential and is never included in diagnostics.

The Java client independently implements the source-described activation/login/status routes, authenticated profiles, catalog references, regional channels and selected-content session response. It does not construct a theplatform or CDN fallback. Missing or unsupported returned media/DRM data causes an explicit selected-content failure.

Media3 1.11.1 was verified against Android’s release page and Google Maven. Android Widevine handles the returned license normally, with no CDM alteration, key extraction or security-level changes. License acceptance, first decoded frame and active advancement have separate evidence events. prepare() alone proves none of them.

Android Keystore AES-GCM protects native session/bookmarks/history. Restoration verifies the account afresh. UI content references are session-local UUIDs. Credentials, activation codes, cookies, IDs and media URLs stay in native code. Response boundaries, HTTPS-only routes and structural parser diagnostics are enforced. Media uses no account cookies; playback authorization is origin-scoped and cross-origin license redirects fail.

The desktop anonymous configuration request returned HTTP 406, including with the current reference header. It did not produce configuration JSON or account authorization. The signed Android TV app returned HTTP 200 for configuration and code creation, generated a real TV activation code and canceled without saving it. That establishes real activation bootstrap only. Do not replace these results with fixtures or claim provider success without actual account/DRM/frame/playing evidence.
