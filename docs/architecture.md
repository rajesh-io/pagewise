# Architecture

Pagewise uses a modular clean layering architecture:

```
Compose UI + ViewModel (unidirectional StateFlow)
        ↓
Domain models & pure Kotlin utilities (:core:model)
        ↓
Repositories (Room + DataStore + Readium + OkHttp)
```

## Key Design Choices

1. **Single source of truth**: Room (`PagewiseDatabase`) is authoritative for books, reading positions, highlights, bookmarks, collections, reading sessions, vocabulary entries, and OPDS catalogs. UI observes `Flow`.
2. **Locator-first positions**: Every reading position and highlight stores a serialized Readium `Locator` JSON string (`href`, `progression`, `totalProgression`, `text`). Raw page numbers are never persisted.
3. **Sync-ready entities from day one**: Every user-data record carries a stable UUID primary key, `updatedAt` timestamp, and nullable `deletedAt` tombstone so backup restore and multi-device sync converge deterministically via `SyncMergeEngine`.
4. **Isolated Readium adapter**: All Readium parsing, opening, preference mapping, and search calls live inside `:core:readium` behind `PublicationEngine`.
5. **Security boundary**: Untrusted EPUBs pass through `EpubSecurityValidator` before Readium opens them (zip-slip, entry count, single-entry size, total size, and compression ratio checks).
