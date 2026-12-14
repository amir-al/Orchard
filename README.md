# Orchard Messenger
Orchard Messenger is an unofficial modified fork of [Cherrygram](https://github.com/arsLan4k1390/Cherrygram), a third-party Telegram client. It is not endorsed by Cherrygram's authors.

This is an unofficial fork of the original [Telegram App for Android](https://github.com/DrKLO/Telegram).

This repository is an experimental independent fork, not an official Telegram or Cherrygram repository.

**Public source limitations:** The iOS-style and compact message menus, local message filtering, bottom folders and advanced CameraX code are not implemented in the published source. The public-build compatibility files preserve extension points for future independent Orchard implementations; they are not functional yet. These features remain on the [development roadmap](FEATURE_ROADMAP.md), not removed from the project. No installable APK has been verified.

## Current Maintainers

- [arsLan4k1390](https://github.com/arsLan4k1390)
- You? :)

## Contributors

- [arsLan4k1390](https://github.com/arsLan4k1390)


## Discussion

Join the [Cherrygram official channel](https://t.me/cherrygram)

Join the [Cherrygram official group](https://t.me/CherrygramSupport)


## API, Protocol documentation

Telegram API manuals: https://core.telegram.org/api

MTproto protocol manuals: https://core.telegram.org/mtproto


## Building Orchard Messenger

The experimental build branch is `orchard-glass` (the last green baseline is preserved on `local-features`). Its Android application ID is `io.github.amir_al.orchard`, so the fork can coexist with the original app. See [the fork build instructions](.github/CHERRYGRAM_BUILD.md) for GitHub Actions, signing, and private configuration. The original source attribution and license notices are retained.

## Upstream compilation guide (reference)

You will require Android Studio 2025.1.4, Android NDK 27.2.12479018 and Android SDK 36.

1. Clone the Cherrygram source code with its submodules:
   ```bash
   git clone --recursive --shallow-submodules https://github.com/arslan4k1390/Cherrygram.git Cherrygram
   ```
   In case you forgot the `--recursive` flag, change to the `Telegram` directory and run:
   ```bash
   git submodule init && git submodule update --init --recursive --depth=1
   ```
2. Switch to `main_Reproducible_Builds` branch and follow the instructions listed in `README.md`
3. Fill out storeFile, storePassword, keyAlias, keyPassword in all module build.gradle files (TMessagesProj_App, TMessagesProj_AppHuawei, TMessagesProj_AppStandalone) to sign your app.
4. Go to https://console.firebase.google.com/, create two android apps with application IDs uz.unnarsx.cherrygram and uz.unnarsx.cherrygram.beta, enable Firebase Messaging and download `google-services.json`, which should be copied into `TMessagesProj` folder.
5. Open the project in the Studio (note that it should be opened, NOT imported).
6. Fill out values in `TMessagesProj/src/main/java/uz/unnarsx/cherrygram/Extra.kt` – each variable contains a link explaining where to get the required data.
7. You are ready to compile and use Cherrygram.


## Thanks to:
- [Catogram](https://github.com/Catogram/Catogram) and [Nekogram](https://gitlab.com/Nekogram/Nekogram)
- [exteraGram](https://github.com/exteraSquad/exteraGram) and [OwlGram](https://github.com/OwlGramDev/OwlGram)
- [Telegraher](https://github.com/nikitasius/Telegraher) and [Telegram Monet](https://github.com/c3r5b8/Telegram-Monet)


## License

Cherrygram is licensed under the [GNU General Public License v3.0 or later](LICENSE), with [additional terms](ADDITIONAL_TERMS.md)
about attribution and the use of the Cherrygram name, logos and app icons.
