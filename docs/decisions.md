# Engineering Decisions

## 1. Readium Kotlin Toolkit 3.1.2 + AGP 8.10.1 + Kotlin 2.1.21
- **Context**: Readium 3.4.0 targets AGP 9.3.1, Gradle 9.7.0, and Kotlin 2.4.20. While newer, AGP 9 introduces built-in Kotlin plugin changes that complicate standard multi-module Hilt + KSP + Room setups in CI environments.
- **Decision**: Pin Readium Kotlin Toolkit **3.1.2** with **AGP 8.10.1**, **Kotlin 2.1.21**, **KSP 2.1.21-2.0.2**, **Hilt 2.56.2**, **Room 2.7.1**, and **Compose BOM 2025.05.00**. Because Readium is isolated behind `:core:readium`, upgrading to 3.4.0/AGP 9 later stays contained.

## 2. Serialized `ReaderSettings` in DataStore
- **Context**: Pagewise has ~45 reader, typography, accessibility, and privacy settings.
- **Decision**: Persist `ReaderSettings` as a version-tolerant `kotlinx.serialization` JSON document (`ignoreUnknownKeys = true`, `encodeDefaults = true`) inside DataStore Preferences. Adding a setting requires no migration and maps directly into `BackupPayload`.

## 3. Room Schema Export & Non-Destructive Migrations
- **Context**: Never lose the reader's place, highlights, or notes.
- **Decision**: Enable `room { schemaDirectory("$projectDir/schemas") }` and `exportSchema = true`. Never use `fallbackToDestructiveMigration()`.

## 4. Warm Paperback Color Palette & Verified Contrast
- **Context**: Spec mandates >= 7:1 contrast on Paper and Night and >= 4.5:1 across all other themes.
- **Decision**: Encode pure Kotlin `ContrastUtils` in `:core:model` and assert WCAG contrast ratios in `PagewiseModelTest`.
