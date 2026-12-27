# Pagewise

An offline-first, private, paperback-inspired EPUB reader for Android built with **Kotlin**, **Jetpack Compose (Material 3)**, and the **Readium Kotlin Toolkit 3.1.2**.

## Highlights

- **Reading comes first**: Edge-to-edge `EpubNavigatorFragment`, warm paper themes (Paper, Sepia, Gray, Night, Black, High Contrast), live `Aa` typography sheet (font size, family, line height, margins, publisher styles toggle, justification, warm filter), configurable tap zones, keyboard/volume navigation, and Reading Locators that survive layout changes.
- **Private & offline-first**: No account, no ads, no analytics SDKs. `INTERNET` is used strictly for user-initiated OPDS browsing, opt-in sync, and web dictionary fallback.
- **Hardened EPUB handling**: Archive validation blocks zip-slip / path traversal, enforces entry count / uncompressed size / compression ratio caps, disables JavaScript by default, and maps malformed/DRM files to calm error messages.
- **Study tools**: Readium Decoration highlights (color-blind-safe palette with non-color cues), bookmarks, chapter-grouped incremental in-book search, and export to Markdown (Obsidian/Notion-friendly), HTML, JSON, and plain text.
- **Power features**: Read aloud (TTS + Media3 module), OPDS 1.x/2.0 catalog browser, calm local reading stats & yearly recap, single-file JSON backup/restore with tombstone-safe merges, optional WebDAV & KOSync helpers, and searchable Settings.

## Module Structure

```
:app                  App shell, Hilt root, NavHost, splash, EPUB intents
:core:model           Pure Kotlin entities, WCAG contrast math, sync merge, exporters
:core:database        Room DB (exported schema), Paging 3 queries, tombstones
:core:datastore       DataStore Preferences for ReaderSettings & watched folders
:core:ui              Design tokens, reusable components, generated covers, Design Gallery
:core:readium         Readium 3.1.2 wrapper, security validator, preference mapper
:feature:library      Library grid/list, shelves, SAF import, folder scan, details, onboarding
:feature:reader       Edge-to-edge EPUB reader hosting EpubNavigatorFragment
:feature:annotations  Highlights, bookmarks, filtering, multi-format export
:feature:search       Incremental Readium SearchIterator UI
:feature:tts          Read aloud controls, sleep timer, pronunciation rules
:feature:stats        Local stats, 7-day bar chart, streaks, measured WPM, yearly recap
:feature:opds         OPDS 1.x/2.0 catalog browser & downloader hook
:feature:sync         JSON backup/restore, WebDAV sync provider, KOSync helper
:feature:settings     Grouped, searchable Settings & Dictionary lookup helper
```

## Build & Test

Requires Android SDK 36 (minSdk 26, targetSdk 35) and JDK 17/21.

```bash
./gradlew testDebugUnitTest assembleDebug
```

## Documentation

- [Architecture](docs/architecture.md)
- [Engineering Decisions](docs/decisions.md)
- [Import / Export & Backup Format](docs/import-export-format.md)
- [Contributing](docs/contributing.md)
