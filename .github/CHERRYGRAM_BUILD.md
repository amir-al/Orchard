# Building the fork

The workflow **Build Orchard Messenger APKs** builds the standalone Android release on every push to `local-features`. It keeps the stable application ID `uz.unnarsx.cherrygram.fork` and uses the upstream SDK 36, NDK 27.2.12479018, CMake 3.22.1, Gradle 9.9.2 and Java 17. Its outputs are arm64-v8a, armeabi-v7a and universal APKs (as emitted by Gradle), plus SHA-256 checksums.

## Private configuration

Add these Actions repository secrets under Settings → Secrets and variables → Actions:

| Secret | Value |
|---|---|
| CHERRYGRAM_EXTRA_KT_BASE64 | Base64-encoded complete Extra.kt compatible with this source revision, including your own Telegram API credentials and required configuration. |
| CHERRYGRAM_KEYSTORE_BASE64 | Base64-encoded authorized Android signing keystore. |
| CHERRYGRAM_STORE_PASSWORD | Keystore password. |
| CHERRYGRAM_KEY_ALIAS | Signing key alias. |
| CHERRYGRAM_KEY_PASSWORD | Signing key password. |
| CHERRYGRAM_GOOGLE_SERVICES_JSON_BASE64 | Base64-encoded google-services.json from your own Firebase project, registered for uz.unnarsx.cherrygram.fork. |

Use `base64 -w0 FILE` on Linux or `base64 < FILE | tr -d '\n'` on macOS. Never commit these values or send them in chat. The upstream public source omits Extra.kt; its reproducible-build branch provides a starting template but this version may require additional declarations. Obtain your Telegram API credentials at https://my.telegram.org. Firebase configuration should be for your own project before production use.

## Updating an installed app

The fork now has a distinct application ID and can coexist with the official Cherrygram. No original signing key is needed. For updates to Orchard Messenger, use the same personal signing key and a nondecreasing version code.

To run the workflow, enable Actions on the fork if necessary and push to local-features. Download the artifact from the completed run. The workflow excludes the upstream Telegram upload task and does not publish to any external service. No APK is considered built until the workflow has succeeded.

If running a manual workflow from the Actions page, note GitHub requires workflow_dispatch to exist on the default branch. The local-features push trigger works without changing main, when Actions is enabled.

## Automatic compile check

When the release secrets are missing, Actions now uses a CI-only copy of the upstream reproducible-build template, with additional declarations required by the current public source, and a disposable key. This mode checks compilation and APK packaging but deliberately does **not** upload an APK. It is not a usable app configuration. A real release still needs a complete, compatible Extra.kt and your permanent signing key. Never reuse the disposable CI key. The public source also contains private-configuration-dependent account checks; the CI template is not an audited replacement for that configuration.

## Creating your own signing key

Install a JDK (Java 17) on your computer. Run the following in a private local directory (outside the repository):

```bash
keytool -genkeypair -v -keystore cherrygram-personal.p12 -storetype PKCS12 -alias cherrygram -keyalg RSA -keysize 2048 -validity 10000
```
Choose a strong password when prompted. Keep a safe backup of the keystore and password. Use the same keystore for all future updates, and use the same password for both store and key for PKCS12. Encode the file as base64 locally and add it as CHERRYGRAM_KEYSTORE_BASE64 in Actions Secrets, along with the password and alias secrets. Do not upload the keystore to a public repository or artifact.

The launcher name is Orchard Messenger, an unofficial fork based on [Cherrygram](https://github.com/arsLan4k1390/Cherrygram). Compile checks use a synthetic Firebase file; release builds require your own Firebase project. No placeholder build is published. Android SDK packages are installed directly using the runner's sdkmanager (no obsolete `tools` package).

## Public native build compatibility

The main upstream branch references unpublished native source directories (`jni/colorado` and `jni/security`). To build using the published source, this fork uses the upstream maintainer's matching public native files from [main_Reproducible_Builds, commit 8782f154](https://github.com/arsLan4k1390/Cherrygram/tree/8782f154836876fad2950ad4a818b2cfde5fad56): `jni/CMakeLists.txt`, `jni/jni.c` and `jni/TgNetWrapper.cpp`. These files omit the unpublished modules as the upstream public build does. No dummy native code or third-party replacement binaries are added. On future upstream updates, re-check the corresponding reproducible-build revision. This build differs from the official APK's private native implementation.

## Public implementation limits and CI preflight

The published reproducible source at upstream commit `8782f154836876fad2950ad4a818b2cfde5fad56` contains interface-only replacements for the alternate message menus, filters, bottom folders, advanced CameraX and main tabs preview. Orchard uses the maintainer's public compatibility files and matching callers, not the missing private code. The unavailable menu, filtering and bottom-folder controls explain this limitation; the regular Telegram camera remains available. Do not interpret the removed donation gates as implementations of these features. The public variants also omit the private remote command, account wipe and signature-dependent proxy manipulation paths. This is not a comprehensive security review.

CI compiles the library's Kotlin and Java tasks before invoking full APK assembly, so managed-source errors can be diagnosed without spending time on the native build first. Gradle caching is enabled only for placeholder compile checks, not for builds using private configuration.
