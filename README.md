# Pagewise

An offline-first, private, paperback-inspired EPUB reader for Android built with **Kotlin**, **Jetpack Compose (Material 3)**, and the **Readium Kotlin Toolkit 3.1.2**.

## Highlights

- **Reading comes first**: Edge-to-edge `EpubNavigatorFragment`, bundled open-licensed reading fonts (Literata, Source Serif 4, EB Garamond, Atkinson Hyperlegible, Lexend + Readium's OpenDyslexic), warm paper themes (Paper, Sepia, Gray, Night, Black, High Contrast), full `Aa` typography sheet, chapter-tick scrubber with back-to-previous-position chip, footnote inline popup, selection ActionMode toolbar (highlight, underline, note, save word, copy), tablet side panel, brightness swipe, orientation lock, and Reading Locators that survive layout changes.
- **Private & offline-first**: No account, no ads, no analytics SDKs. `INTERNET` is used strictly for user-initiated OPDS browsing/downloads, opt-in sync, and web dictionary fallback. Sync credentials are encrypted via Android Keystore (AES-256-GCM).
- **Hardened EPUB handling**: Archive validation blocks zip-slip / path traversal, enforces entry count / uncompressed size / compression ratio caps, disables JavaScript by default, and maps malformed/DRM files to calm error messages.
- **Study tools**: Readium Decoration highlights/underlines (color-blind-safe palette with non-color cues), bookmarks, saved vocabulary list with sentence context, chapter-grouped incremental in-book search with instant jump-to, and export to Markdown (Obsidian/Notion-friendly), HTML, JSON, and plain text.
- **Power features & platform polish**: Live Android `TextToSpeech` read aloud with voice picker, sleep timer countdown, and pronunciation rules; OPDS 1.x/2.0 browser with sub-feeds, pagination, optional basic auth, and direct download-to-library; calm local reading stats & yearly recap; JSON backup/restore + scheduled WorkManager backups + WebDAV/KOSync helpers; local diagnostics screen; adaptive monochrome launcher icon, app shortcuts, and Glance home-screen widget.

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
