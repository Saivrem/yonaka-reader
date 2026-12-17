# Reading history and profiles

[Yonaka Reader](../README.md)

## V2 profiles

Reader 0.28.0 uses a new database named `reader-v2.sqlite3`. The first launch starts
with default settings and an empty library, history and bookmark list. There is no
automatic transfer. Older versions still use their original `reader.sqlite3`, `profile.path`
and switch journal. V2 uses separate files for profile selection and interrupted moves,
including when the two versions share a data directory.

## Drag and drop and saved state

Drop one image, PDF, ZIP/CBZ archive, or image folder anywhere in the application content.
The Open dialog also accepts folders. Dropping multiple objects is rejected with an
explanation; unsupported or corrupt sources leave the current book visible.

Open starts in the last successfully opened directory, including after a restart.
A deleted or unreadable directory falls back to the home folder. Cancelled dialogs
and failed opens do not change the saved directory; application reset clears it.

A local SQLite database stores theme, scale and last-directory preferences, plus the last displayed
page, page count, reading direction and spread mode for each book. Library chapters use their chapter IDs.
Direct entries use the current folder or document path together with the explicitly selected
root, when present. The same document can have independent positions in each context.
Opening an image explicitly takes you to that image. Page names are used
before numeric positions, so inserting earlier pages does not shift the bookmark.
If the saved page was removed, its old position is clamped to the remaining pages.
Moving or renaming a book creates a new history entry.

Named bookmarks live in a separate table in the same profile. Each entry stores its own reading state and work path. Removing a recent book or resuming elsewhere preserves its bookmarks.

The `root_directories` table stores the folders used by **Refresh** in this profile. Explicit imports register their folders.
If the table is still empty when you click **Refresh**, Reader saves the distinct parent
directories of all stored book paths in one transaction, including books removed from
the shelf and paths on disconnected drives. Saving these directories does not restore
books by itself. A book returns when a scan finds a readable chapter.
Paths from another operating system stay in the profile. Reader lists them as unavailable
and continues refreshing local folders. Stopping a scan cancels queued folder registrations.
A database write already in progress can finish.
Reset clears the folder list along with the library and leaves the directories on disk untouched.

The library keeps works and chapters in `library_works` and `library_chapters`.
Direct file and directory sessions use `file_openings`. Each `reading_positions` row belongs
to a chapter or a direct opening. Membership in `recent` is independent of chapter progress.
Removing a direct opening also removes its position, card and private metadata.
Custom library artwork is a thumbnail in `metadata`. The default first-page preview is generated
on demand. Titles and descriptions stay in the profile when you refresh the shelf.

Reader stores V2 in these locations.

- macOS: `~/Library/Application Support/YonakaReader/reader-v2.sqlite3`
- Windows: `%APPDATA%/YonakaReader/reader-v2.sqlite3` (fallback: `~/AppData/Roaming/YonakaReader/reader-v2.sqlite3`)
- Linux: `$XDG_DATA_HOME/yonaka-reader/reader-v2.sqlite3` (fallback: `~/.local/share/yonaka-reader/reader-v2.sqlite3`)

Custom translation files live in the active data folder under `translations/`. When switching data folders, use translation export and import to bring a catalog to the new folder.

For portable storage, override the directory before `-jar`:

```bash
java -Dyonaka.dataDir=./reader-data -jar build/libs/yonaka-reader-0.28.0.jar
```

### Reset and compatibility

Use **Help → Reset comic database…** to clear settings, library membership, completion marks and reading history. The
confirmation defaults to Cancel. After a successful reset the app closes; the next
launch uses defaults. Image files, PDFs, folders and ZIP/CBZ archives are never deleted.
Reset is transactional: if clearing any table fails, all retain their data.
Queued saves are drained before reset, and late loading callbacks cannot repopulate it.
This is an application reset, not secure erasure of SQLite pages. No automatic database copies are created.

The SQLite schema version is independent of the application version. V2 starts at
schema 4. Reader creates all tables and indexes in one transaction, checks the schema
version on startup and enables foreign keys and WAL journaling. SQLite can create adjacent
`-wal` and `-shm` files. Unknown versions are rejected without changing their data.
You can continue reading without persistent storage after a database failure.
**Help → Reset comic database…** requires explicit confirmation. A failed reset leaves
the original database in place.

## Switching profiles

Profile selection is stored in `reader-v2.path` in the standard data directory. Moving a
profile closes pending writes and SQLite first. A small `reader-v2-switch.properties`
metadata journal permits completing an interrupted move; it is not a database backup.
A missing selected profile produces an error instead of silently creating an empty one.
The explicit `yonaka.dataDir` launch option takes precedence and disables the folder switch.
