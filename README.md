# Yonaka Reader ・ 夜中

Read manga, comics and image folders on macOS, Windows and Ubuntu. Open a PDF, ZIP or CBZ
directly, or add a series to your library and pick up from the last chapter you read.
Reader also opens [ZIP and CBZ books containing chapter archives](docs/reading.md#chapter-archives)
without requiring you to unpack them.

<p align="center">
  <img src="docs/images/two-page-spread.png" width="900" alt="Two-page manga spread with the thumbnail sidebar open">
</p>

## Install

[Download the latest release](https://github.com/Saivrem/yonaka-reader/releases/latest).
This guide covers Yonaka Reader 0.34.0.
Native packages include Java. Extract portable archives completely before launching.

| Platform | Package | Installation |
| --- | --- | --- |
| macOS · Apple Silicon | DMG | Drag **Yonaka Reader.app** to Applications. |
| Windows · x64 | MSI or ZIP | Run the MSI or launch **Yonaka Reader.exe** from the extracted folder. |
| Ubuntu · x64 | DEB or TAR.GZ | Run `sudo apt install ./YonakaReader-*-linux-x64.deb` or extract the portable archive. |

The macOS app is ad-hoc signed and the Windows binaries are unsigned.
See [package details](docs/packaging.md) for Windows file associations and uninstall steps.
Each release includes `SHA256SUMS` and a standalone [JAR for Java 25](docs/building.md#run).

Reader uses [PDFium](THIRD_PARTY_NOTICES.md#pdfium) to render PDF pages, covers
and thumbnails on the platforms above. PDFBox reads the document structure
and renders pages with form fields to keep their contents visible. It also
takes over if PDFium cannot load or fails on a document. Reading PDFs works
offline. No browser or separate PDF installation is required.

**Upgrading from 0.27.1 or earlier?** Reader starts with an empty [V2 profile](docs/storage.md#v2-profiles).
Your old profile stays available to the previous version. Use **Add folder…** to rebuild your shelf.

## Open your first book

1. Drop one folder, JPEG, PNG, GIF, PDF, ZIP or CBZ into the window, or click **Open a book** (`Cmd/Ctrl+O`).
2. Use `←` and `→` to turn pages. Press `P` for a spread, `M` for manga or `C` for comics.
   If the cover belongs on its own, press `Shift+P`.
3. Press `W` to fit a tall page to the window width. Use `↑` and `↓` to scroll.
   Use `Shift+←` and `Shift+→` to scroll sideways when zoomed in.
4. Click the page counter to jump to a page, or press `Shift+G` to pick one from the grid.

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
| <img src="docs/images/controls/previous-volume.png" width="24" height="24" alt=""> Previous volume (`Shift+↑`) |  | <img src="docs/images/controls/read-left-to-right.png" width="24" height="24" alt=""> Read left to right |
| <img src="docs/images/controls/next-volume.png" width="24" height="24" alt=""> Next volume (`Shift+↓`) |  | <img src="docs/images/controls/spread.png" width="24" height="24" alt=""> Toggle two-page spreads |

Use `Cmd` on macOS and `Ctrl` on Windows and Linux.
See [all shortcuts](docs/reading.md#keyboard-shortcuts), [zoom and gestures](docs/reading.md#scrolling-zoom-and-panning)
and [how to switch volumes](docs/reading.md#switching-volumes).

## Bookmarks

Click the ribbon beside the page grid or choose **Bookmarks → Add bookmark…**.
Enter a name or accept the suggestion. Choose the bookmark from **Bookmarks** to restore
the page, reading direction, spread and pairing. Library bookmarks follow the book’s
current title. Direct bookmarks group separately by path. Use **Manage bookmarks…**
to delete one or all.

## Pick up where you left off

Every **Home** card shows **From library** (books icon) or **Opened directly** (page icon)
under the title. With **Group by folder** on, one folder can have two cards. Each resumes
its own latest entry. **File → Open Recent** shows the same labels beside the titles.

Choose **Chapters** to see the opening method and page before each title. Hover for
the full name and path. One PDF can have [three independent positions](docs/reading.md#recently-read).

## Library

Choose **File → Library**, then **Add folder…**. For a series like
`Manga/Title/Volume 1/04.zip`, add **Manga** to keep all volumes under **Title**.
[How folders become books](docs/reading.md#library).

Reader skips folder scans at startup. Click [**Refresh**](docs/reading.md#refresh-and-reimport)
to find new books and changes to existing series.

On writable drives, Reader saves a [hidden identity file](docs/storage.md#book-identity).
Move it with the book so Reader can recognize the new location.

<p align="center">
  <img src="docs/images/library-shelf.png" width="900" alt="Library shelf showing After the Rain as a folder and a CBZ archive">
</p>

Click a cover for the chapter list or **Continue reading** to resume.
Reader looks for cover artwork automatically. If your books use names like `poster.jpg`,
add `poster` under [**Settings → Library → Cover search keywords**](docs/reading.md#cover-search-keywords).
Use <img src="docs/images/controls/edit.png" width="22" height="22" alt="pencil"> **Edit book** to change the title, description or cover without changing your files.
**Choose image…** starts in the book’s folder.

<p align="center">
  <img src="docs/images/library-editor.png" width="529" alt="Edit book with the title, description and cover for After the Rain">
</p>

**Remove from library** deletes the book’s shelf progress, bookmarks, history and edits.
Your source files and direct readings stay intact. A later scan can add the book back as unread.
[Compare removal, reimport and reset](docs/storage.md#what-gets-deleted).

<p align="center">
  <img src="docs/images/library-card.png" width="450" alt="After the Rain card with chapter count, Start reading and the trash button">
</p>

## Guides

- [Reading and navigation](docs/reading.md) covers page turns, library scans and settings.
- [Reading history and profiles](docs/storage.md) explains how to move books and profile data.
- [Translation guide](docs/translations.md) shows how to create and share a language in **Settings → Translations**.
- [Build and test](docs/building.md) and [native packages](docs/packaging.md) cover development and distribution.

**Help → Report an issue** opens the GitHub issue form. **Help → Translation guide**
opens the guide on GitHub. If the browser is unavailable, copy the address from the dialog.

**Help → Reset comic database…** clears the active profile, including **all bookmarks**,
after confirmation. [Check what gets deleted](docs/storage.md#reset-and-compatibility).

## License

Yonaka Reader is distributed under the [GNU General Public License v3](LICENSE).
See [third-party notices](THIRD_PARTY_NOTICES.md) for bundled components.

Copyright (C) 2026 Denis Sheviakov
