# Reading history and profiles

[Yonaka Reader](../README.md)

## V2 profiles

Reader 0.28.0 introduced a new database named `reader-v2.sqlite3`. The first launch starts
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
If a different UUID occupies a direct path, Reader skips the old position and last volume.
Saving the first displayed page replaces the previous book’s direct history and artwork.
For a selected folder this covers all its volumes, including those you have yet to open
in the new book. An image and its containing folder have separate positions but share
the same physical marker. Replacing the album retires both sets of direct positions.
A failed save keeps the previous entries intact. Reader retries on the next displayed page. Without a readable marker, Reader uses the path.
Opening an image explicitly takes you to that image. Page names are used
before numeric positions, so inserting earlier pages does not shift the bookmark.
A direct opening can fall back to the nearest remaining page number when a page is removed.
Shelf reimport requires an exact page match. Direct history remains scoped to the selected paths.

Named bookmarks store their own reading state and work path. A direct bookmark also
remembers the book’s UUID when available. Removing a Recent card preserves bookmarks.
Reader checks the saved identity before following a bookmark or continuing into another
volume. A stale card or reading session cannot delete or overwrite the replacement’s progress.

Bookmarks on the shelf use the current book title in both the menu and the bookmark manager.
Direct bookmarks group by path, separately from any shelf book at the same location.

The `root_directories` table stores the folders used by **Refresh** in this profile. Explicit imports register their folders.
If the table is still empty at startup or during manual **Refresh**, Reader saves the distinct parent
directories of the books still on the shelf in one transaction, including paths on
disconnected drives. Removing a book preserves registered folders.
Paths from another operating system stay in the profile. Reader lists them as unavailable
and continues refreshing local folders. Stopping a scan cancels queued folder registrations.
A database write already in progress can finish.
Reset clears the folder list along with the library and keeps your documents and directories.

The library keeps works and chapters in `library_works` and `library_chapters`.
Direct file and directory sessions use `file_openings`. Each `reading_positions` row belongs
to a chapter or a direct opening. Membership in `recent` is independent of chapter progress.
Grouping entries on Home leaves their positions and metadata independent.
Removing a direct opening also removes its position and private metadata.
Removing a library entry from Recent keeps the book and its progress.
Removing the book from the shelf deletes its metadata, chapters, chapter positions,
shelf bookmarks and associated Recent entries together. Direct openings and their
bookmarks remain independent. A later import assigns new book and chapter IDs.

## Book identity

When a book is imported or opened directly, Reader tries to save a small hidden marker.
A folder uses `.yonaka`. A standalone archive or PDF uses a file beside it, for example
`.Moon.cbz.yonaka`. On Windows Reader also sets the hidden attribute. The marker holds a UUID
with a Reader signature. It contains no paths, titles, positions or personal details.
Reader never needs to write inside a ZIP, CBZ or PDF. Read-only books work by path.

Move the marker with the book and add the new parent folder if needed. During Refresh,
Reader checks for a known marker inside the scanned folders before grouping new paths.
For example, moving `Series/01.cbz` together with `Series/.yonaka` into `Author/Series`
keeps the series separate from other books under `Author`. If a chapter at the destination
previously belonged to another book, Reader flags that book for reimport. Its saved
data stays in the profile until you confirm the change. Reader checks the UUID,
relative chapter paths, source types and file attributes. It reuses
the library entry when the previous path is gone under a reachable parent and the layout
still matches. A disconnected original leaves the move pending. A copy with both locations
available needs confirmation before it receives a fresh UUID.

After a confirmed move, direct positions and bookmarks at the old path require the original
UUID. A different book without a marker at that location starts with its own reading history.

An unknown UUID identifies a new book even if the path was used before.
Once another book has claimed a path, the displaced book needs its own UUID to return.
Removing the replacement and scanning the same folder again cannot transfer the original
book’s metadata or progress to the replacement. This applies to direct positions and
bookmarks even after the replacement loses its marker. Reader rejects late page saves and bookmarks
if the chapter has moved, another book owns the path or reimport is pending.

Reader restores a copy’s previous marker only after a confirmed rollback or a separate
check that finds the previous owner in SQLite. A confirmed commit keeps the new UUID
even if resetting the connection fails. Reader warns about the failure, discards the
connection and tries to reopen the existing profile. An uncertain write is never replayed
automatically. Check the saved data before retrying it.

Reader checks the owner's marker, file size and last modification time before reusing
a previous archive or PDF validation. A different UUID always triggers a fresh check.
Reader compares any newly calculated fingerprint with the stored one, even when the file size
and timestamp match. If a chapter disappears between scanning and saving, Reader rolls back
that import batch. A previously stored chapter without a fingerprint requires reimport.
ZIP and CBZ use the image entries’ names, sizes and
CRC values in the same natural order used for reading. Repacking the same images
in a different archive order preserves progress. PDFs use a streaming SHA-256 digest. A timestamp
change alone updates the cache without requiring reimport. A cached Refresh can miss edits
that preserve both file attributes. ZIP edits that preserve the indexed checksums can also go unnoticed.
Image folders use the names and sizes of their pages. Adding, removing or changing a
chapter requires [confirmed reimport](reading.md#library). Reader preserves progress if
all saved pages still exist. A full reset of reading progress replaces every chapter ID
so an older session cannot restore deleted positions or bookmarks.

Direct openings and a shelf book can share the same marker. Removing a library card from
Recent only hides its history. Removing a direct opening, deleting a shelf book or resetting
a readable profile releases its marker after the last owner in that profile is gone.
A disconnected or read-only drive can keep the file. Reader leaves unrecognized marker
contents alone. The marker is separate from the UUID of the cover thumbnail.

## Cover thumbnails

Keep `thumbs/` beside `reader-v2.sqlite3` when copying the profile. Each book or direct opening
owns one PNG named `thumbs/<uuid>.png`. The `metadata.thumbnail_id` column stores only the UUID.
Each Recent card displays the thumbnail of its latest entry. For a library chapter this is the
same image as on the shelf. Browsing these cards does not decode the original pages.

On import or direct opening, Reader looks for a supported image whose filename contains
`cover` in any letter case. It checks the work root, the folder beside a document and the
pages of the selected volume (the first chapter for a library work), including entries inside
ZIP and CBZ files. It tries matching names in natural order and skips unreadable artwork.
If none is readable, Reader falls back to the first page. Opening an individual image limits
the search to that image's folder.

The same scaling and PNG encoding apply to every cover. New and replacement thumbnails
keep their proportions and fit within 640 × 768 pixels. Reader reuses existing PNGs at their
original size. Replacing a cover saves a new file and removes the old one after
the database update succeeds. Editing text alone preserves the UUID. If a PNG is missing or empty,
refreshing the library or reopening a direct entry can generate a new preview from the book.
A manually chosen image cannot be recovered from the database alone.

Removing a direct entry or a library book deletes its thumbnail after the database change
commits. On startup Reader checks for UUID-named PNGs without a metadata reference
and removes them. If another writer holds SQLite, cleanup waits until a later startup.
Unrelated filenames and symbolic links are left alone.

## Profile locations

Reader stores V2 in these locations.

- macOS: `~/Library/Application Support/YonakaReader/reader-v2.sqlite3`
- Windows: `%APPDATA%/YonakaReader/reader-v2.sqlite3` (fallback: `~/AppData/Roaming/YonakaReader/reader-v2.sqlite3`)
- Linux: `$XDG_DATA_HOME/yonaka-reader/reader-v2.sqlite3` (fallback: `~/.local/share/yonaka-reader/reader-v2.sqlite3`)

Custom translation files live in the active data folder under `translations/`. When switching data folders, use translation export and import to bring a catalog to the new folder.

For portable storage, override the directory before `-jar`:

```bash
java -Dyonaka.dataDir=./reader-data -jar build/libs/yonaka-reader-0.29.0.jar
```

### Reset and compatibility

Use **Help → Reset comic database…** to clear settings, library membership, completion marks, cover thumbnails and reading history. The
confirmation defaults to Cancel. After a successful reset the app closes and the next
launch uses defaults. Image files, PDFs, folders and ZIP/CBZ archives are never deleted.
A rolled-back reset preserves all tables. If Reader cannot confirm the result, it warns
you and closes so the current session cannot overwrite a possibly cleared profile.
Queued saves are drained before reset, and late loading callbacks cannot repopulate it.
This is an application reset, not secure erasure of SQLite pages. No automatic database copies are created.

The SQLite schema version is independent of the application version. V2 starts at
schema 5. Reader creates the full layout in one transaction. It checks the schema
version and all required tables and columns on startup and before switching or moving profiles. Earlier development layouts
are incompatible and have no automatic migration. Reader enables foreign keys and WAL journaling. SQLite can create adjacent
`-wal` and `-shm` files. Unknown versions are rejected without changing their data.
You can continue reading without persistent storage after a database failure.
**Help → Reset comic database…** requires explicit confirmation.

## Switching profiles

Profile selection is stored in `reader-v2.path` in the standard data directory. Moving a
profile drains pending writes and closes SQLite first. Reader copies the thumbnails before
moving the database and keeps the original files until the new profile is selected.
Reader rejects a symbolic link in place of the database file before a profile switch.
A new destination must be free of Reader thumbnail files. An existing profile retains
its own thumbnails. A small `reader-v2-switch.properties` journal lets Reader recover
an interrupted move.
A missing selected profile produces an error instead of silently creating an empty one.
The explicit `yonaka.dataDir` launch option takes precedence and disables the folder switch.
