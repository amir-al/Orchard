# Building the fork

The workflow **Build Orchard Messenger APKs** runs fast managed-source validation on every push to `local-features`. To request APK assembly, open Actions → Build Orchard Messenger APKs → Run workflow, choose branch `orchard-glass` and mode `arm64` or `full`. The experimental branch uses the independent application ID `io.github.amir_al.orchard` and uses the upstream SDK 36, NDK 27.2.12479018, CMake 3.22.1, Gradle 9.9.2 and Java 17. Its outputs are arm64-v8a, armeabi-v7a and universal APKs (as emitted by Gradle), plus SHA-256 checksums.

## Private configuration

Add these Actions repository secrets under Settings → Secrets and variables → Actions:

| Secret | Value |
|---|---|
| CHERRYGRAM_EXTRA_KT_BASE64 | Base64-encoded complete Extra.kt compatible with this source revision, including your own Telegram API credentials and required configuration. |
| CHERRYGRAM_KEYSTORE_BASE64 | Base64-encoded authorized Android signing keystore. |
| CHERRYGRAM_STORE_PASSWORD | Keystore password. |
| CHERRYGRAM_KEY_ALIAS | Signing key alias. |
| CHERRYGRAM_KEY_PASSWORD | Signing key password. |
| CHERRYGRAM_GOOGLE_SERVICES_JSON_BASE64 | Base64-encoded google-services.json from your own Firebase project, registered for io.github.amir_al.orchard. |

Use `base64 -w0 FILE` on Linux or `base64 < FILE | tr -d '\n'` on macOS. Never commit these values or send them in chat. The upstream public source omits Extra.kt; its reproducible-build branch provides a starting template but this version may require additional declarations. Obtain your Telegram API credentials at https://my.telegram.org. Firebase configuration should be for your own project before production use.

## Updating an installed app

The new application ID is distinct from both the old Orchard ID and official Cherrygram. Android treats it as a new installation; app data and signing continuity do not transfer. The fork has a distinct application ID and can coexist with the official Cherrygram. No original signing key is needed. For updates to Orchard Messenger, use the same personal signing key and a nondecreasing version code.

To run the workflow, enable Actions on the fork if necessary and push to local-features. Download the artifact from the completed run. The workflow excludes the upstream Telegram upload task and does not publish to any external service. No APK is considered built until the workflow has succeeded.

If running a manual workflow from the Actions page, note GitHub requires workflow_dispatch to exist on the default branch. The local-features push trigger works without changing main, when Actions is enabled.

## Automatic compile check

When the release secrets are missing, Actions now uses a CI-only copy of the upstream reproducible-build template, with additional declarations required by the current public source, and a disposable key. In fast mode this checks managed-source compilation only; in ARM64 or full mode it also checks APK packaging. Neither placeholder mode uploads an APK. It is not a usable app configuration. A real release still needs a complete, compatible Extra.kt and your permanent signing key. Never reuse the disposable CI key. The public source also contains private-configuration-dependent account checks; the CI template is not an audited replacement for that configuration.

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

## Fast development builds

| Mode | Trigger | Scope |
|---|---|---|
| fast | Every push; optional manual run | Kotlin/Java compilation; no explicit native assembly, APK verification or upload |
| arm64 | Manual | Managed compilation, then only arm64-v8a standalone APK |
| full | Manual | Managed compilation, then normal arm64-v8a, armeabi-v7a and universal APK outputs |

Both APK modes require complete release configuration for artifact upload; without it they validate packaging only. Fast checks always use synthetic configuration even when release secrets are present. Full release builds retain the original signing and package checks.

CI reuses a Gradle daemon across invocations, enables build and dependency caching for public placeholder validation, skips already installed SDK packages, and only installs additional native tools for APK modes. The retry helper retries HTTP 429 dependency failures at most twice; genuine compilation failures stop immediately. The fast mode holds the version code at its base value to avoid unnecessary cache invalidation; Git commit and build-date metadata can still invalidate tasks. Full builds may remain expensive. Actual speed and the task graph must be measured in CI, not inferred from the workflow alone.

A green fast check does not imply a usable APK or runtime feature correctness. Use ARM64 for quicker real-device testing on compatible devices; use full for the final multi-ABI release. The other ABI remains supported.

## Java compatibility follow-up

The public upstream snapshot also lacks the reaction-glass and profile-effects classes and several newer message-menu, folder and camera method signatures. Orchard retains compatibility entry points and uses ordinary Telegram gesture timing, profile gifts, layout and playback. The optional profile effects and carousel remain inactive. These small adapters are Orchard code, not recovered private implementations. The obsolete donor bulletin path remains disabled. Camera layout defaults are provisional and only used if the currently unavailable CameraX path is activated. A successful CI run and runtime tests are still required.

## Orchard package and offline Glass Lab APK

The `orchard-glass` branch uses `io.github.amir_al.orchard`. Source namespaces and launcher alias class names inherited from Cherrygram are intentionally retained for compatibility and attribution. Contacts account type, MIME types and authenticator target package use the new ID. Upstream main verified at 1e1d11303c954ef614f47fcc3fc78d92d5e438d8 (zero commits behind before this patch); reproducible compatibility source 8782f154836876fad2950ad4a818b2cfde5fad56. The `local-features` baseline is unchanged.

A push to orchard-glass with [apk] in the commit message requests ARM64 assembly; future ordinary pushes remain fast checks. Release artifact publication still requires all six release secrets including Firebase registered for the new package. No official or fake Telegram credentials are used for an installable messaging release.

The independent workflow **Orchard Glass Lab (offline APK)** packages the exact same legacy renderer, shader and capture-interface sources as the experimental branch into a tiny standalone Android 10+ activity, with no network permission, no Telegram credentials and no native Telegram libraries. Its package is `io.github.amir_al.orchard.glasslab`; it is not the messenger and does not replace it. The CI-generated disposable signing key is suitable only for this offline lab; uninstall the previous lab if a later build has a different signature. It cannot be used to sign a real Orchard release. Download the artifact ZIP, extract the APK and install it. This is a hardware test vehicle, not proof of actual chat rendering performance.
