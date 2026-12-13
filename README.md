# Orchard Messenger

An unofficial, independent Android Telegram client based on [Cherrygram](https://github.com/arsLan4k1390/Cherrygram) and [Telegram for Android](https://github.com/DrKLO/Telegram).

Orchard Messenger is a personal fork focused on customization, a cleaner settings experience, and locally implemented messaging features. It is not affiliated with or endorsed by Cherrygram or Telegram.

## Project status

**Development / experimental builds.** A successful installable build has not yet been verified.

| Component | Details |
| --- | --- |
| App name | Orchard Messenger |
| Android application ID | `uz.unnarsx.cherrygram.fork` |
| Development branch | [local-features](https://github.com/amir-al/Cherrygram/tree/local-features) |
| Upstream base | Cherrygram 11.7.0 / Telegram 13.4.6 |

The separate application ID allows the fork to coexist with the original Cherrygram installation. The default `main` branch is retained as a reference snapshot; the modified app source lives on `local-features`.

## Features

- Customizable bottom folder navigation and message menus.
- Local message filtering and appearance options.
- Streamlined settings without donation screens or promotional prompts.
- Distinct app identity and launcher icons.

Telegram's official Premium subscription and server-side features are unchanged.

## Builds and source

- [Development source](https://github.com/amir-al/Cherrygram/tree/local-features)
- [GitHub Actions](https://github.com/amir-al/Cherrygram/actions)
- [Build and signing instructions](https://github.com/amir-al/Cherrygram/blob/local-features/.github/CHERRYGRAM_BUILD.md)

Compilation checks are not installable releases. A release requires valid application configuration, a separate Firebase project and a permanent signing key. Use the same key for future updates.

To clone the working branch (replace the repository URL with its current GitHub address if renamed):

```bash
git clone --branch local-features --recurse-submodules https://github.com/amir-al/Cherrygram.git
```

## Attribution and licensing

Orchard Messenger is based on [Cherrygram by arsLan4k1390](https://github.com/arsLan4k1390/Cherrygram), itself based on Telegram for Android. Original copyright notices and contributor attributions are retained.

The development branch contains the [GNU GPL v3 or later license](https://github.com/amir-al/Cherrygram/blob/local-features/LICENSE) and [upstream additional terms](https://github.com/amir-al/Cherrygram/blob/local-features/ADDITIONAL_TERMS.md). See the applicable license notices in the source files of each branch.

Thanks also to the contributors of [Catogram](https://github.com/Catogram/Catogram), [Nekogram](https://gitlab.com/Nekogram/Nekogram), [exteraGram](https://github.com/exteraSquad/exteraGram), [OwlGram](https://github.com/OwlGramDev/OwlGram), [Telegraher](https://github.com/nikitasius/Telegraher) and [Telegram Monet](https://github.com/c3r5b8/Telegram-Monet).
