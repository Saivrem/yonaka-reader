# Reading history and profiles

[Yonaka Reader](../README.md) · [What gets deleted](#what-gets-deleted) · [Move a profile](#switching-profiles) · [Move a book](#book-identity)

## V2 profiles

V2 uses `reader-v2.sqlite3`. Introduced in the 0.28.0 codebase, it first shipped in
[0.29.0](https://github.com/Saivrem/yonaka-reader/releases/tag/v0.29.0).
If you used 0.27.1 or earlier, expect default settings and an empty library, history
and bookmark list. Use **Add folder…** in Library to add books.
Reader leaves the old `reader.sqlite3` and `profile.path` in place without transferring data.

Reader 0.34.0 keeps the V2 schema. For [chapter archives](reading.md#chapter-archives),
the saved source identifies the outer file and the full entry name. Earlier versions
cannot open those entries. Use 0.34.0 or later with a profile containing nested chapters.

## Profile locations

Choose **Settings → Data → Open folder** to find the active profile.
The default location depends on your system.

| System | Data folder | Fallback |
| --- | --- | --- |
| macOS | `~/Library/Application Support/YonakaReader/` | — |
| Windows | `%APPDATA%/YonakaReader/` | `~/AppData/Roaming/YonakaReader/` |
| Linux | `$XDG_DATA_HOME/yonaka-reader/` | `~/.local/share/yonaka-reader/` |

For a backup, quit all Reader instances and copy the entire active data folder.
Keep the database, any SQLite `-wal` and `-shm` files, [cover thumbnails](#cover-thumbnails)
and custom `translations/` together. Back up your books separately. Reader stores their paths.

## Switching profiles

Choose **Settings → Data → Change…**, select a folder and confirm. Reader closes.
Launch it again to use the selected profile.

- **Empty folder** — Reader moves the current database and thumbnails. Choose a writable
  folder without leftover SQLite or Reader thumbnail files.
- **Existing V2 profile** — Reader switches to that collection. The previous profile stays
  in its own folder. The two collections remain separate.

Books stay where they are. Use [translation export and import](translations.md) to bring
local catalogs along. Reader records the selection in `reader-v2.path` in the default
folder and uses `reader-v2-switch.properties` to recover an interrupted move.
If the selected folder is missing, reconnect it and restart Reader.

To keep data beside the standalone JAR, run this from the JAR’s folder.
The launch option overrides the saved selection and disables **Change…** for that run.

```sh
java -Dyonaka.dataDir=./reader-data -jar yonaka-reader-0.34.0.jar
```

## What gets deleted

All actions below leave your original books in place. The effect on saved data depends
on where you take the action.

| Action | What changes |
| --- | --- |
| Remove a Library entry from **Recent** | Hides the entry. Shelf progress and bookmarks remain. |
| Remove a direct file or folder entry from **Recent** | Clears its position, details and thumbnail. Bookmarks remain. Individually opened images share a position within their folder. |
| **Remove from library** | Deletes the book’s shelf metadata, cover, history, progress, finished marks and shelf bookmarks. Direct readings survive. Registered folders remain, so a later scan can add the book back as unread. |
| Confirm **Reimport** | Keeps title, description and cover. If even one saved page or bookmark is missing, clears all shelf progress, finished marks, history and bookmarks for that book. [Review the warning](reading.md#refresh-and-reimport). |
| **Bookmarks → Manage bookmarks… → Delete all…** | Deletes every bookmark in the active profile after confirmation. |

The trash button on a [grouped Recent card](reading.md#recently-read) applies to every entry
on that card. The other card for the same folder stays intact. Use **Chapters** to remove just one entry.

### Reset and compatibility

**Help → Reset comic database…** asks for confirmation. **Cancel** is the default.
**Reset and quit** clears the active database, including **all bookmarks**, settings,
registered folders, the shelf, reading positions, finished marks and history. Reader
also removes saved cover thumbnails. Your books and local translation files stay in place.

Reader creates no backup. If it rejected the database at startup, confirming a reset
deletes all user tables and views. To recover data, cancel and open the profile with
a compatible build.

V2 uses SQLite schema 5, independent of the app version. Reader checks the version
and required tables and columns. It can run without saving progress if the database
fails to open. It never automatically resets an incompatible profile.
If a write’s outcome is uncertain, reopen the profile and check your data before retrying.

## Book identity

On writable storage, Reader saves a small hidden file containing a unique book ID (UUID).
Look for `.yonaka` inside a book folder or a file such as `.Moon.cbz.yonaka` beside a
standalone document. The marker contains no paths or reading history. Without a marker,
Reader normally relies on the path.

- **Moving a shelf book** — Move the marker and chapters together. Use **Add folder…**
  for the new parent if needed. Reader checks the ID and chapter layout. The old path
  must be gone and its parent reachable. A disconnected original leaves the move pending.
- **Keeping both copies** — With both locations accessible, choose **Add copy** to give
  the copy a new ID and separate progress.
- **Replacing a book** — A different ID starts a new history at that path. Open the new
  book directly. Saving the first displayed page clears the old direct positions and artwork
  for all volumes that shared the marker. For an image folder, this includes positions
  saved by opening individual images and by opening the folder itself. Direct history
  and bookmarks at the old location do not follow a shelf move.

Several openings can share a marker. Reader can remove it when you remove the last
entry using it in the active profile. An offline or read-only drive can retain it.

A direct opening can fall back to a page number if the saved page disappears.
Library requires an exact page match. Let **Refresh** finish before deciding to reimport.
During reimport, Reader checks each saved chapter and page address. A replacement
image at the same address retains that position. An unreadable replacement chapter
can stop reimport before Reader resets any positions.

Refresh can reuse a previous check when an image-only archive or PDF keeps the same owner, path,
size and modification time. Edits preserving those attributes can go unnoticed. A fresh
check compares PDF contents or the names, sizes and CRCs of images in a ZIP or CBZ.
The first refresh after upgrading rechecks older ZIP and CBZ indexes. For chapter
containers, Reader checks the names, sizes and CRCs of the chapter entries too.
For image folders Reader compares page names and sizes, so replacing an image with one
of the same name and size can also go unnoticed.

Reader uses temporary files for individual nested chapters. It permits a chapter of up
to 512 MiB, with up to 1 GiB of temporary chapter copies open at once. Each image file
inside a chapter can be up to 128 MiB before image decoding. Temporary paths are never
saved in bookmarks or progress.

## Cover thumbnails

For chapter archives the shelf uses matching artwork beside the chapters, with the
first page of the first chapter as a fallback. **Use first page** goes straight to
that page. Chapter previews use the first page of the chapter you opened. Reader
reuses a saved preview. If the preview is missing, Reader can use the open chapter
even when you have already turned past its first page.

Reader checks the selected book folder, then the folder beside the document, then
the volume itself. A series uses its first volume for the shelf cover. In each
location, Reader looks for [keywords](reading.md#cover-search-keywords) anywhere in
the image name, ignoring case, parent folders and the extension. Earlier keywords
win. For the same keyword, an exact match comes first, then natural filename order
(`logo.png`, `logo2.png`, `logo10.png`). Reader skips unreadable candidates and
falls back to the first page.

**Edit book → Choose image…** accepts JPEG, PNG or GIF. **Use first page** ignores named artwork.

When you open a volume in a library series, Reader saves a separate preview for Home.
It uses the first page of a PDF. For a ZIP, CBZ or image folder, it looks for a cover
inside that volume, then falls back to its first page. Reader checks the volume’s
fingerprint before creating or repairing a preview. If the contents have changed,
run **Refresh** and review any reimport prompt.

Reader stores previews in `thumbs/<uuid>.png` at up to 640 × 768 pixels for offline use.
Home and Library reuse previews in memory for the current cards and nearby shelf rows.
If you replace a PNG under the same name outside Reader, restart the app to see the change.
Keep the original artwork if you may need it again. Reader can regenerate a default
cover from the book, but a missing custom preview cannot be recovered from SQLite.
At startup Reader removes unreferenced UUID-named PNGs from `thumbs/`.
