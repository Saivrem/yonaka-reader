# Yonaka Reader ・ 夜中

A desktop reader for manga, comics and folders of images on macOS, Windows and Ubuntu.
Drop a volume into the window, read a few pages and close it. The next time you open
the book, Yonaka picks up where you left off.

<p align="center">
  <img src="docs/images/two-page-spread.png" width="900" alt="Two-page manga spread with the thumbnail sidebar open">
</p>

## Install

The native packages for Yonaka Reader 0.29.0 include Java. Building from source requires JDK 25.

**Upgrading from 0.27.1 or earlier?** This version starts with an empty [V2 profile](docs/storage.md).
Your old library, settings, history and bookmarks remain available to the previous version.
Use **Add folder…** to populate the new library.
The standalone JAR runs on Java 25.

Download the installer or portable package from the [latest release](https://github.com/Saivrem/yonaka-reader/releases/latest).
Native packages include Java; extract portable archives completely before launching.

| Platform | Package | Installation |
| --- | --- | --- |
| macOS · Apple Silicon | DMG | Open the DMG and drag **Yonaka Reader.app** into Applications. |
| Windows · x64 | MSI or ZIP | Run the MSI, or extract the portable ZIP and launch **Yonaka Reader.exe**. |
| Ubuntu · x64 | DEB or TAR.GZ | Install the DEB with `sudo apt install ./YonakaReader-*-linux-x64.deb`, or extract the portable archive. |

The Windows MSI adds Reader to **Open with** and keeps your existing defaults.
To review default apps, check ZIP, CBZ, PDF, JPG, JPEG, PNG or GIF during setup,
or use **Select all**. Click **Finish** and confirm any changes in Windows Settings.
Leave all boxes unchecked to skip Settings.

Each release also includes the standalone JAR and `SHA256SUMS`. The macOS build is
ad-hoc signed and the Windows build is unsigned. See the [packaging guide](docs/packaging.md)
for platform details, local builds and uninstall instructions.

## Open your first book

New profiles follow the system appearance. Choose **Options → Theme** to keep Ayu Light or Ayu Dark.

- Drop **one folder, image, PDF or archive** into the window, or click **Open a book**.
- Read **PDF** volumes and **ZIP/CBZ** archives directly. Loose pages can be **JPEG, PNG or GIF**.
  Pages are sorted naturally, so page 2 comes before page 10.
- Press **Right** for the next page. Press **P** for a two-page spread and choose
  manga (right to left) or comics (left to right) on the toolbar. Press **Shift+P** to shift the pairing by one page.
- Use **G** to jump to a page number or **Shift+G** to pick
  a page from the thumbnail grid.

Choose **Help → Report an issue** to open the new issue form for Yonaka Reader in your browser.

## Toolbar controls

The bottom toolbar has three groups. Within each group, the buttons appear in the order shown below.

| Books and views | Page navigation | Zoom and reading mode |
| --- | --- | --- |
| <img src="docs/images/controls/home.png" width="24" height="24" alt=""> Home · recent books (`Cmd/Ctrl+Shift+H`) | <img src="docs/images/controls/first.png" width="24" height="24" alt=""> First page | <img src="docs/images/controls/fit-screen.png" width="24" height="24" alt=""> Fit the whole page or spread |
| <img src="docs/images/controls/library.png" width="24" height="24" alt=""> Library (`Cmd/Ctrl+Shift+L`) | <img src="docs/images/controls/previous.png" width="24" height="24" alt=""> Previous page or spread | <img src="docs/images/controls/fit-width.png" width="24" height="24" alt=""> Fit page width |
| <img src="docs/images/controls/open.png" width="24" height="24" alt=""> Open a book | **24 / 180** · Jump to a page | <img src="docs/images/controls/fit-height.png" width="24" height="24" alt=""> Fit page height |
| <img src="docs/images/controls/page-grid.png" width="24" height="24" alt=""> Browse the page grid | <img src="docs/images/controls/next.png" width="24" height="24" alt=""> Next page or spread | <img src="docs/images/controls/zoom-out.png" width="24" height="24" alt=""> Zoom out |
| <img src="docs/images/controls/add-bookmark.png" width="24" height="24" alt=""> Add bookmark | <img src="docs/images/controls/last.png" width="24" height="24" alt=""> Last page | <img src="docs/images/controls/zoom-in.png" width="24" height="24" alt=""> Zoom in |
| <img src="docs/images/controls/fullscreen.png" width="24" height="24" alt=""> Toggle fullscreen |  | <img src="docs/images/controls/read-right-to-left.png" width="24" height="24" alt=""> Read right to left |
| <img src="docs/images/controls/previous-volume.png" width="24" height="24" alt=""> Previous volume |  | <img src="docs/images/controls/read-left-to-right.png" width="24" height="24" alt=""> Read left to right |
| <img src="docs/images/controls/next-volume.png" width="24" height="24" alt=""> Next volume |  | <img src="docs/images/controls/spread.png" width="24" height="24" alt=""> Toggle two-page spreads |

Open a book with `Cmd+O` on macOS or `Ctrl+O` on Windows and Linux. On macOS, use the system fullscreen command in **View**, the green window button, or the reader shortcut (default `Ctrl+Cmd+F`). On Windows and Linux, choose **View → Full Screen** or press `F11`.
While reading, use `←` / `→` or `Page Up` / `Page Down` to turn pages and `W` / `H` / `S` to fit width, height or the whole page.
Pan a magnified page with the wheel, trackpad or scrollbars, or drag the page with the left or middle mouse button. Ctrl/Command+wheel and macOS pinch zoom around the pointer on the page. Toolbar and keyboard zoom keep the center in view.
Text fields keep their typing and editing keys. See [Keyboard shortcuts](docs/reading.md#keyboard-shortcuts) for the full list or change them in **Settings → Shortcuts**.

By default, **Previous volume** and **Next volume** stop at the beginning and end of the book.
Enable **Settings → Reading → Wrap volumes** to go from the last volume to the first and back.
This also applies when you choose to continue into the adjacent volume by turning a page.

Opening an image keeps you in its folder. Open a folder to include the volumes directly
inside it and in its immediate subfolders. Opening an archive or PDF takes you to compatible
neighbors in the same directory. A library book follows its own chapter list.

## Bookmarks

Choose **Bookmarks → Add bookmark…** or click the ribbon with a plus beside the page grid.
Press Enter to keep the suggested name, or type your own. Open **Bookmarks → work → bookmark**
to restore the saved page, reading direction, spread mode and pairing. Bookmarks remain available
from Home and Library. **Manage bookmarks…** lets you delete one entry or confirm deletion of all bookmarks in the profile.

Library chapters use their work on the shelf. Outside the library, a chapter such as
`Love Hina/Chapter 3` or `Love Hina/03.cbz` groups under `Love Hina`. A standalone image folder
or file with an ambiguous name has its own group.

## Pick up where you left off

**Home** and **File → Open Recent** show up to six cards. With **Group by folder**
enabled, books from the same folder share a card across formats and opening methods.
For example, two PDFs in `Development` share a card. A PDF in `Development/java` has its own.

Click the card to continue the last entry, or choose **Chapters** to resume or remove
one entry. **File**, **Folder** and **Library** each keep their own page, direction and
spread mode. If two library entries have the same chapter name, Reader shows the book
titles and adds a short ID when those titles also match.
The card's trash button removes the whole group from Recent.
Removing a library entry preserves its progress on the shelf. Removing a direct entry
clears its saved position and details. Both actions keep bookmarks and files.
[How Recent groups books](docs/reading.md#recently-read).

Use **File → Library**, the Library toolbar button or **Cmd/Ctrl+Shift+L** to keep a series on your shelf. Choose **Add folder…** and confirm a directory to import books in the background.
For `Manga/Title/Volume 1/04.zip` and `Manga/Title/Volume 2/05.zip`, add **Manga**.
Open **Title** from Library or Home to step from chapter 4 to chapter 5.
ZIP and CBZ archives can share a folder and follow one natural order. Keep PDFs and loose
image pages in separate folders. A cover image such as `Front Cover.jpg` can sit beside the archives.
The scan report explains which files were skipped in mixed folders.
[How the reader groups chapters](docs/reading.md#library).
You can read while the first import adds books to the shelf. Click the progress indicator
in the upper-right corner of Library to see counts, skipped paths and reasons or to stop the import.
Reports stay available even at 100% until you quit. If you close Reader during an import
or refresh, choose **Stop and quit** to keep the chapters already saved and exit, or **Cancel**
to keep working. If the scan finishes while you decide, the dialog shows the result before Reader quits.

Reader checks remembered folders quietly at startup. The progress indicator appears only when
you request a refresh or import. If a scan is already running, you’ll see its report.
If a drive is disconnected, its books stay on the shelf as **Unavailable**. Reconnect it and refresh.
When a book gains or loses chapters, or an existing chapter changes, click **Reimport**
on the card to confirm the new layout. Reader keeps your edits. If any saved
position or bookmark points to a missing page, confirming clears the book’s entire shelf
progress, history, completion marks and bookmarks. Direct reads stay separate.

On writable media, Reader creates a hidden [.yonaka identity file](docs/storage.md#book-identity)
in the book folder or beside a standalone document. Move it with the book. If both copies
are available, choose **Add copy** to give the new one a separate identity.

The same progress indicator shows one report for all folders. If no folders are registered,
Refresh uses the paths of books still on the shelf to find and remember their parent folders.
Refresh keeps your edits and reading progress. Search by title, description or path.
Click the **×** inside the search field to clear the query
while keeping the filter and sort order.

Use **Continue reading** to reopen the last chapter. Scroll through the cards to browse the collection. Opening Library again
returns to the top of the shelf.

<p align="center">
  <img src="docs/images/library-shelf.png" width="900" alt="Library shelf showing After the Rain as a folder and a CBZ archive">
</p>

Reader looks for an image with `cover` anywhere in its filename when importing or opening a book.
If none is readable, it uses the first page. Library and Home show the saved thumbnail even when the
book is offline. Keep the [profile's thumbs folder](docs/storage.md#cover-thumbnails) with its database.

Click the <img src="docs/images/controls/edit.png" width="22" height="22" alt="pencil"> **Edit book** button beside the trash button.
Edit the title and description, then choose an image for the cover or select **Use first page**.
**Save** updates the library without renaming or modifying your files.

<p align="center">
  <img src="docs/images/library-editor.png" width="529" alt="Edit book with the title, description and cover for After the Rain">
</p>

Click the trash button on a library card and confirm **Remove from library** to delete
the book's title, description, thumbnail, library history, progress and bookmarks for all chapters.
Reader keeps your files and all progress and bookmarks from direct openings. If **Refresh** or
**Add folder…** finds the book again, it starts unread with its original title and a new thumbnail.

<p align="center">
  <img src="docs/images/library-card.png" width="450" alt="After the Rain card with chapter count, Start reading and the trash button">
</p>

## Guides

- [Reading and navigation](docs/reading.md) — gestures, keyboard shortcuts, library import and appearance.
- [Reading history and profiles](docs/storage.md) — data locations, moving a profile and resetting the database.
- [Build and test](docs/building.md) — JDK 25, Gradle, running from source and CI.
- [Native packages](docs/packaging.md) — build a DMG, MSI, DEB or portable distribution.

## License

Yonaka Reader is distributed under the [GNU General Public License v3](LICENSE).
See [third-party notices](THIRD_PARTY_NOTICES.md) for bundled components.

Copyright (C) 2026 Denis Sheviakov

## Translation
Open **Settings → Translations** to add or edit a language, import a JSON file, or export a translation to share. See the [translation guide](docs/translations.md).
