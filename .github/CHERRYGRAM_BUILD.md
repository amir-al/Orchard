# Building the fork

The workflow **Build Orchard Messenger APKs** runs fast managed-source validation on ordinary pushes to `local-features` and `orchard-glass`. To request APK assembly, open Actions → Build Orchard Messenger APKs → Run workflow, choose branch `orchard-glass` and mode `arm64` or `full`. The experimental branch uses the independent application ID `io.github.amiral.orchard` and uses the upstream SDK 36, NDK 27.2.12479018, CMake 3.22.1, Gradle 9.9.2 and Java 17. Its outputs are arm64-v8a, armeabi-v7a and universal APKs (as emitted by Gradle), plus SHA-256 checksums.

## Private configuration

Add these Actions repository secrets under Settings → Secrets and variables → Actions:

| Secret | Value |
|---|---|
| ORCHARD_TELEGRAM_API_ID | Decimal API ID from your own application at my.telegram.org. |
| ORCHARD_TELEGRAM_API_HASH | 32-character hexadecimal API hash from the same application. |
| CHERRYGRAM_KEYSTORE_BASE64 | Base64-encoded authorized Android signing keystore. |
| CHERRYGRAM_STORE_PASSWORD | Keystore password. |
| CHERRYGRAM_KEY_ALIAS | Signing key alias. |
| CHERRYGRAM_KEY_PASSWORD | Signing key password. |
| CHERRYGRAM_GOOGLE_SERVICES_JSON_BASE64 | Base64-encoded google-services.json from your own Firebase project, registered for io.github.amiral.orchard. |

Use `base64 -w0 FILE` on Linux or `base64 < FILE | tr -d '\n'` on macOS. Never commit these values or send them in chat. Orchard now tracks a public Extra.kt compatibility implementation. The workflow generates only OrchardBuildCredentials.kt from validated API credentials and the signing certificate; the old CHERRYGRAM_EXTRA_KT_BASE64 secret is no longer needed. Obtain your Telegram API credentials at https://my.telegram.org. Firebase configuration should be for your own project before production use.

## Updating an installed app

The new application ID is distinct from both the old Orchard ID and official Cherrygram. Android treats it as a new installation; app data and signing continuity do not transfer. The fork has a distinct application ID and can coexist with the official Cherrygram. No original signing key is needed. For updates to Orchard Messenger, use the same personal signing key and a nondecreasing version code.

To run the workflow, enable Actions on the fork if necessary and push to local-features. Download the artifact from the completed run. The workflow excludes the upstream Telegram upload task and does not publish to any external service. No APK is considered built until the workflow has succeeded.

If running a manual workflow from the Actions page, note GitHub requires workflow_dispatch to exist on the default branch. The local-features push trigger works without changing main, when Actions is enabled.

## Automatic compile check

In `fast`, `check-arm64` and `check-full` modes, Actions generates synthetic credentials and uses a disposable key with the same checked-in Extra.kt. These modes never upload a Messenger APK. Signed `arm64` and `full` builds fail immediately if any release secret is missing, rather than silently falling back to placeholder validation. It is not a usable app configuration. A real release still needs your Telegram API credentials, Firebase configuration and permanent signing key. Never reuse the disposable CI key. The public source also contains private-configuration-dependent account checks; the CI template is not an audited replacement for that configuration.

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
| fast | Ordinary pushes; manual | Kotlin/Java compilation; no packaging |
| check-arm64 | Manual; `[check-apk]` push to orchard-glass | Runtime dependency preflight, ARM64 assembly and verification; no upload |
| check-full | Manual | Preflight, multi-ABI assembly and verification; no upload |
| arm64 | Manual; `[apk]` push to orchard-glass | Signed ARM64 APK; all seven secrets required |
| full | Manual | Signed multi-ABI APKs; all seven secrets required |

The APK modes first resolve the standalone runtime graph and download external artifacts with a single Gradle worker, before compilation and native assembly. This preflight does not replace full assembly. The retry helper handles HTTP 429/502/503/504 with five attempts, exponential backoff and jitter; ordinary compilation errors fail immediately. Tests for the retry helper run without real network requests or sleeps. No repository mirrors or dependency versions are changed.

Public validation writes Gradle caches; signed release builds restore only, disable task-output caching and configuration caching, and never write private build state to shared caches. Native ABI, signature and package verification precede publication; ARM64 mode requires exactly one arm64-v8a APK, and full mode checks both splits and the universal APK. A successful packaging check is not a distributable APK. Only successful signed builds publish an artifact. Runtime device testing remains necessary.

## Java compatibility follow-up

The public upstream snapshot also lacks the reaction-glass and profile-effects classes and several newer message-menu, folder and camera method signatures. Orchard retains compatibility entry points and uses ordinary Telegram gesture timing, profile gifts, layout and playback. The optional profile effects and carousel remain inactive. These small adapters are Orchard code, not recovered private implementations. The obsolete donor bulletin path remains disabled. Camera layout defaults are provisional and only used if the currently unavailable CameraX path is activated. A successful CI run and runtime tests are still required.

## Orchard package and offline Glass Lab APK

The `orchard-glass` branch uses `io.github.amiral.orchard`. Source namespaces and launcher alias class names inherited from Cherrygram are intentionally retained for compatibility and attribution. Contacts account type, MIME types and authenticator target package use the new ID. Upstream main verified at 1e1d11303c954ef614f47fcc3fc78d92d5e438d8 (zero commits behind before this patch); reproducible compatibility source 8782f154836876fad2950ad4a818b2cfde5fad56. The `local-features` baseline is unchanged.

A push to orchard-glass with [check-apk] in the commit message requests credential-free ARM64 packaging validation; [apk] requests signed ARM64 assembly. Ordinary pushes remain fast checks. Release artifact publication still requires all seven release secrets including Firebase registered for the new package. No official or fake Telegram credentials are used for an installable messaging release.

The independent workflow **Orchard Glass Lab (offline APK)** packages the exact same legacy renderer, shader and capture-interface sources as the experimental branch into a tiny standalone Android 10+ activity, with no network permission, no Telegram credentials and no native Telegram libraries. Its package is `io.github.amiral.orchard.glasslab`; it is not the messenger and does not replace it. The CI-generated disposable signing key is suitable only for this offline lab; uninstall the previous lab if a later build has a different signature. It cannot be used to sign a real Orchard release. Download the artifact ZIP, extract the APK and install it. This is a hardware test vehicle, not proof of actual chat rendering performance.

## Orchard-owned release configuration

Only the seven named Actions secrets are required. No private Kotlin source is accepted. The generated OrchardBuildCredentials.kt and local signing/Firebase inputs are gitignored; CI deletes generated credentials and never uploads placeholder-configured Messenger release or packaging-check APKs. The separately isolated offline fixture is the explicit exception. API ID/hash are format-checked, not validated against Telegram servers until login. The SMS Retriever app hash is derived from the signing certificate and package. Google ID-token login, official-app passkeys and Firebase Phone Number Verification remain disabled until a separately authorized and tested integration exists; normal Telegram phone/email-code/2FA flows must be device-tested. Firebase project registration is checked structurally, not authenticated to Firebase servers. Configure the Android package io.github.amiral.orchard and register your signing certificate fingerprints if needed for your Firebase features.

The legacy private compatibility fields remain unconfigured; blank donation and badge list endpoints are ignored rather than opened or treated as app-directory filenames. No license or Telegram Premium entitlement is granted. This is not a full runtime security audit: inherited Cherrygram remote configuration, updater, analytics and other public-service callers need a separate review before broader distribution. The first release is for controlled device testing, not public production use.

## Application ID refinement

The permanent intended application ID is `io.github.amiral.orchard` (Glass Lab: `io.github.amiral.orchard.glasslab`). Previous development APKs have a different Android identity; they do not upgrade in place. If Firebase was registered for an earlier ID, add a new Android app in the existing Firebase project and download a matching google-services.json. The Telegram API application ID/hash and permanent signing key need not change. Source namespaces remain unchanged.

## Native offline development fixture (Android 10+, ARM64)

Select **offline-arm64** on orchard-glass or push a commit with [offline-apk]. The app uses a separate package (io.github.amiral.orchard.offline), temporary signing and synthetic credentials only. It never uses the production release secrets. The final merged manifest is replaced with a single local launcher and no permissions; CI inspects the APK manifest and refuses to publish if permissions or additional application components are present. This is separate from both Messenger and Glass Lab. The real Telegram DialogCell, ChatMessageCell, RecyclerListView, MainTabsLayout and GlassTabView are used with 160 synthetic dialogs and local message models, inspired by Telegram's public theme preview. Native capture runs the same OrchardLiveTabs controller and shader as the Messenger. The local composer is a test-only Android input, not ChatActivityEnterView, and Contacts/Calls/Settings are synthetic list workloads, not the actual functional screens. There is no login, real user-data import or sending. The fixture is a test of selected real components rather than full DialogsActivity/ChatActivity integration. Launch, scroll, toggle Ultra Max, switch tabs, open a chat, add local text, switch theme, background/resume. Local text is ephemeral. Temporary signing changes between runs; uninstall only the offline fixture before installing an incompatible update. Never uninstall the real Messenger or Glass Lab to install this fixture. Actual device behavior remains to be verified.
