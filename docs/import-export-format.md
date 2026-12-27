# Import / Export & Backup Format

## Single-File Backup (`pagewise-backup.json`)

Schema version: `1` (`BackupPayload`).

```json
{
  "formatVersion": 1,
  "exportedAt": 1735300000000,
  "deviceId": "uuid",
  "books": [],
  "positions": [],
  "highlights": [],
  "bookmarks": [],
  "collections": [],
  "bookCollectionRefs": {},
  "sessions": [],
  "vocabulary": [],
  "catalogs": [],
  "settings": {},
  "bookOverrides": []
}
```

### Conflict Resolution
- **Positions**: Last-write-wins by `updatedAt`. When the remote position is ahead by >= 2% progression, `SyncMergeEngine` emits a `PositionConflict` so the UI can offer "Jump to furthest read".
- **Highlights & Bookmarks**: Merge by UUID choosing the newer `updatedAt`. On an exact timestamp tie, soft-delete tombstones (`deletedAt != null`) win so deletions converge safely.

## Annotation Export Formats
- **Markdown (`md`)**: Grouped by chapter with blockquotes, color labels, progression, date, and notes — paste-ready for Obsidian and Notion.
- **HTML (`html`)**: Self-contained HTML document with escaped content.
- **JSON (`json`)**: Full fidelity including serialized Readium `Locator` JSON.
- **Plain text (`txt`)**: Clean archival format.

## External Importers
`ExternalAnnotationImporter` supports:
- Calibre annotations JSON export (`fromCalibreJson`)
- Moon+ Reader plain-text `.mrexpt` blocks (`fromMoonPlusText`)
