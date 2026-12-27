# Contributing to Pagewise

1. Keep pull requests focused and tested.
2. Add no network calls, trackers, or Android permissions beyond those justified in the spec.
3. Wrap any new Readium API inside `:core:readium`.
4. Ensure UI tokens come from `:core:ui` (`PagewiseSpacing`, `PagewiseShapes`, `MaterialTheme`).
5. Run `./gradlew testDebugUnitTest assembleDebug` before opening a PR.
