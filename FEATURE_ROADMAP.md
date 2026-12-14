# Orchard feature development roadmap

The published Cherrygram source has compatibility classes or interfaces rather than complete implementations of the features below. Orchard will retain these source-level extension points and settings categories and implement its own functionality incrementally. Unavailable settings must not claim to work or be enabled until their implementation and tests exist. Do not copy unavailable proprietary implementations or remove feature scaffolding merely to make CI green.

| Feature | Current status | Acceptance criteria |
|---|---|---|
| Compact message menu | Placeholder | Working accessible compact action layout, appropriate per-message actions and tests |
| iOS-inspired message menu | Placeholder | Context menu rendering, album and keyboard handling, gesture and accessibility tests |
| Bottom folder navigation | Placeholder | Correct positioning, scroll and inset behavior, orientation and navigation tests |
| Local message filtering | Placeholder | Local rules, predictable matching, per-chat exclusions and tests; no server changes |
| Main tabs preview | Placeholder | Accurate preview and edit behavior with persisted settings |
| Profile gift carousel | Placeholder; normal Telegram gift view used | Independent carousel, accessible gestures and navigation tests |
| Profile avatar/music effects | Placeholder; normal FrameLayout and audio playback used | Optional effects without altering media playback or touch handling |
| Advanced CameraX | Placeholder | Device-capability checks, functional camera integration and safe standard-camera fallback |

## Development sequence

1. Establish a successful managed-source check and a signed test APK.
2. Implement one feature at a time in its existing source extension point, with tests.
3. Enable the corresponding setting only when the implementation is functional.
4. Use fast CI for routine changes and ARM64 APK builds for device testing.
5. Verify the full build and runtime behavior before publishing a release.

The existing standard Telegram features, package identity and original source attribution must remain intact. Official Telegram Premium server entitlements are not part of this roadmap.
