# Building Smooth Paramount

Use the checked Gradle wrapper. Install the SDK platform 37.2 and Build Tools 37.0.0, set ANDROID_HOME/JAVA_HOME and accept SDK licenses. The local checked build used verified Temurin 27.0.1.1+4; source/bytecode is Java 17. Existing repository CI is a Java 21 compatibility build. It does not publish builds.

Run `./gradlew assembleDebug assembleRelease lintDebug lintRelease` (Windows: `gradlew.bat`). Without private signing material release uses the local Android debug certificate. The 0.4.4 test APK uses the original local private key; never upload the key. The debug variant uses the .debug application ID for isolated tests. To create your own signed build use private-signing/paramount-preview.jks, alias private-preview, with a local signing.properties password. An independently signed build will not update an existing installation signed with another key.

Provider-reference metadata and dependency verification are under evidence. Source implements actual account and media paths; compilation does not verify authenticated account access or protected playback.
