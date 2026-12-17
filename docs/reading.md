# Reading and navigation

[Yonaka Reader](../README.md)

## Home and Library

**Home** (**Cmd/Ctrl+Shift+H**) shows recently read books. **File → Library**, the books icon beside Home
on the toolbar, or **Cmd/Ctrl+Shift+L** opens the library at the top of its scrollable collection.
Both screens have a visible heading and replace the former tabs. Leaving the reader
saves your progress and unloads the book. The Library shortcut can be changed in
Settings alongside the other controls.

## Supported content

- Images: `jpg`, `jpeg`, `png`, and `gif`
- PDF volumes with scanned or vector pages. For a password-protected volume, open an unlocked copy.
- Archives: `zip` and `cbz`
- Natural file ordering, for example `page2` before `page10`
- Nested image paths inside ZIP/CBZ archives
- Single-page and two-page spreads
- Left-to-right comics and right-to-left manga reading modes
- Fit-to-screen, fit-width, fit-height, zoom, scrolling, and fullscreen modes
- Background image decoding with stale-request protection
- Bounded image caching and next-page prefetch

Animated GIFs play both as standalone files and inside ZIP/CBZ archives, including in
spreads. Sequential background decoding preserves frame offsets, disposal rules,
delays and loop counts, with two frames buffered ahead per visible page. Playback follows a monotonic timeline, so delayed UI ticks do not accumulate slowdown.
There is no frame-count or duration limit; completed passes reopen
the source. Memory for decoded pixels depends on canvas size, not animation length.
Leaving the page cancels playback and closes its file/archive stream. Covers
and sidebar thumbnails intentionally stay static.

Paired pages are displayed at a common height while preserving each page's aspect
ratio, even when their source resolutions differ. **Fit to window** fits the complete
spread and adjusts its scale when the window or thumbnail sidebar changes size.

In two-page mode, press **Shift+P** or select **View → Shift spread by one page** to show the cover alone and pair pages 2–3, 4–5, and so on. Landscape pages stay single. The reader remembers this choice for each book in either reading direction.

### Scrolling, zoom and panning

Scroll vertically with the wheel or horizontally with Shift+wheel. At the usual three-unit setting,
one wheel notch moves 48 logical pixels. Fractional trackpad movements accumulate on each axis.
While either dimension extends outside the viewport, use the scrollbars or drag with the left or
middle mouse button to pan the current page. Reversing direction takes effect immediately. Scrolling
at an edge stays on the same page. When the entire page fits, a horizontal swipe or left-button drag turns one page.
Swipe right to advance in manga mode and left in comics mode.

Toolbar and keyboard zoom keep the viewport center stable. Ctrl+wheel, Command+wheel on macOS
and native macOS pinch keep the detail under the pointer in place as far as the page edges allow.
With the pointer outside the page, zoom uses the viewport center. On Windows and Linux, trackpads
that send Ctrl+wheel work the same way. Manual zoom ranges from 5% to 2000%. Turning the page restores the last fit mode.

On a Mac, point at the page and spread two fingers on the trackpad to zoom in, or pinch
them together to zoom out. The app, executable JAR, Gradle `run` task and shared **Yonaka Reader**
configuration in IntelliJ IDEA enable pinch zoom. For a separate `Main` configuration,
see [VM options](building.md#run). Ctrl/Command+wheel works without the pinch option.

## Reader interface

See the [illustrated toolbar guide](../README.md#toolbar-controls) for each button.

- A welcome screen provides a single Open action and a supported-format hint.
- The toolbar shows the displayed page or spread range and total page count. Click it or press G to jump to a page.
- Vector navigation icons replace font-dependent symbols and emoji.
- The toolbar has dedicated buttons for fit, zoom and reading direction. Hover over a button for its action and shortcut.
- Scale, two-page spread, reading direction and fullscreen states stay synchronized between toolbar, menus and shortcuts.
- Reading controls become available after a book opens. By default, Next on the last page or Previous on the first page keeps the current page and briefly shows “Last page” or “First page”. In **Settings → Reading**, choose **Do nothing**, **Wrap pages within the volume** or **Continue into the adjacent volume**.
- **Previous Volume** and **Next Volume** stop at the ends of the book by default. Reader keeps your page and shows “Beginning of book” or “End of book”. Enable **Wrap volumes** in **Settings → Reading** to go from the last volume to the first and from the first to the last. The same rule applies when a page turn continues into the adjacent volume. The checkbox leaves your page setting unchanged.
- When you open a file directly, including through **Open With** or drag and drop, the file determines the sequence. JPEG, PNG and GIF pages share one natural order in their folder. ZIP and CBZ archives share a sequence, while PDFs follow their own order. Opening an archive directly keeps that local order even if the archive belongs to a library series.
- Press **Escape** to leave fullscreen and continue reading in the window.

## Page thumbnails

Click the centered handle on the sidebar edge, or use **View → Thumbnails** / **T**,
to show or hide the left page panel. The handle remains available when collapsed; its visibility
is saved between launches. Click a thumbnail to open that page, or focus the list,
select a page with the arrow keys and press Enter. The current page or spread is
highlighted and follows reading progress. The panel is shown once a book is open.

Use **View → Grid** or the **Grid** button on the bottom toolbar (the grid button is at the foot of the sidebar in Fullscreen) to fill the reading area with a responsive
thumbnail grid, including while in Fullscreen. Click a page or select it with the
arrow keys and press Enter: the grid returns to the vertical sidebar and opens that
page. **Back to reader** or **Esc** returns without changing the page. Keyboard
navigation returns to the reader, and existing Fullscreen mode is preserved.
The grid scrolls in small increments (48 logical pixels per three-unit wheel notch), including fractional trackpad movement.
The grid reuses the sidebar cache and loads only the visible area plus its margin.

Thumbnails load on two dedicated background workers, visible pages first. A sliding in-memory cache keeps the visible range plus 10 pages before and
10 after it (usually about 25–30 previews, 144 × 192 logical pixels each, backed by up to 432 × 576 pixels for HiDPI screens). Scrolling
evicts previews outside this window and requests previews for the new viewport.
Changing books clears the preview cache. Unreadable previews retain their page number
so the remaining pages can still be browsed.

## Keyboard shortcuts

Open **Settings → Shortcuts** to see the current keys for every reader action. Select a row and choose **Assign…**, then press the new combination. If another action uses that key, confirm the move or cancel to keep both assignments. **Clear** removes all keys for the selected action. **Restore defaults** resets the whole list. Choose **Apply** or **OK** to save your changes and update the menus and toolbar hints.

Page navigation, zoom and reading-mode shortcuts are active while reading a book. Focusing a text field suspends them, including custom bindings, so you can type, move the caret and select text. Standard application chords such as `Cmd/Ctrl+O` remain available in the main window. Custom application shortcuts resume when focus leaves the field.

Default bindings:

| Key | Action |
| --- | --- |
| `Cmd/Ctrl+O` | Open a file |
| `Right`, `Page Down` | Next page |
| `Left`, `Page Up` | Previous page |
| `Shift+G` | Open the page grid |
| `Home`, `End` | First or last page |
| `Command+Shift+H` / `Ctrl+Shift+H` | Home / recently read |
| `Up`, `Down` | Previous or next volume |
| `H`, `W`, `S` | Fit height, width, or screen |
| `+`, `-` | Zoom in or out |
| `P` | Toggle two-page mode |
| `Shift+P` | Shift the two-page pairing by one page |
| `M`, `C` | Manga or comics reading mode |
| `Ctrl+Cmd+F` (macOS), `F11` (Windows/Linux) | Toggle fullscreen |
| `Escape` | Leave fullscreen |
| `G` | Go to page |
| `Cmd+Q` (macOS), `Ctrl+Q` (Linux), `Alt+F4` (Windows) | Exit |

## Recently read

The home screen shows up to 6 recently read books/series with a first-page cover and saved
page progress. Archive cards show the parent folder as the series title and the last opened
filename below it, including when only one volume has been read. The same list is available under **File → Open Recent**. Use
**File → Home** (Command+Shift+H on macOS, Ctrl+Shift+H elsewhere) to return to the shelf while a book is open.

**Group archives by folder** is enabled by default and can be disabled on the home screen.
For a library book with volume folders, Home and Open Recent group the chapters you have opened
under the title from the shelf. The volume appears in each chapter name, such as `Vol 2/01.zip`.
Other archives in the same parent folder share a card. Continue resumes the most recently
read chapter. **Chapters** shows the chapters on the card with individual open and
delete controls. The card's trash button clears the reading history of every chapter
on that card. Grouping examines up to 1,000 recent book states and loads up to 6 covers.
Switch grouping off to see each source separately. This preference survives restarts.

Click a book to resume its saved page, spread mode and reading direction. Images
opened individually share the history entry of their containing directory.
Removing an entry clears its saved page and reading modes. Reopening starts a new
reading history. Files, library membership and completion marks are preserved. Missing or inaccessible sources remain visible
as unavailable. Reopen Home or Open Recent to refresh their availability after
reconnecting a drive. A moved book must currently be opened from its new location;
automatic move detection and transferring progress to a new path are future library work.

Covers are loaded in the background and kept only in bounded memory. An unreadable
cover uses a placeholder; opening the source reports any actual reading error.
Existing reading history is preserved by a transactional schema migration.

## Library

Open **File → Home → Library** to build an explicit shelf, separate from Recently read.
Choose **Add folder…** and confirm the directory. Reader starts importing in the background.
It checks the selected folder and two levels below it, skips symbolic links and leaves your files in place.

- Reader checks each folder separately. Keep one kind of source per folder. All supported loose
  images count as one kind, ZIP and CBZ together form another, and PDFs form a third. Even a loose cover image
  next to a ZIP makes the folder mixed. Reader skips the files in a mixed folder, lists them in
  the report and continues with other folders, including its subfolders within the scan depth.
  Unsupported files such as RAR are skipped individually and do not make the folder mixed.
- Each PDF, ZIP or CBZ directly in the selected folder becomes a book. Loose images there share one book.
- Each immediate subfolder is a work. Importing `manga` groups `manga/title/vol1/chapter.zip` and
  `manga/title/vol2/chapter.zip` under **title**. The chapter names include the volume folder
  and sort in natural order. Selecting `title` itself makes each volume a separate work.
  Deeper subfolders are skipped.
- Open a book with volume folders from Library, Home or Open Recent to follow its chapter list.
  Previous and next volume follow available chapters of the same kind in shelf order.
  Reader skips unavailable chapters and empty image folders. For an older library, use **Refresh**
  or import its folder again to enable this order for existing books.
- While Reader finds files, the indicator at the top right shows activity. Once totals are known
  it shows the percentage of files processed. Open it for the current path, folder and file counts,
  added and known files, and a scrollable list of skipped paths and reasons. Several images can
  count as several files but make up one chapter.
- Reader checks archive entries for supported pages, opens PDFs to check the page count and checks
  loose image headers. Damage inside a page can surface later while reading. Opening a folder of
  images lists pages from disk again, so an unreadable image may still be encountered there.
- Read while the import runs. Saved chapters appear in batches. **Stop import** keeps completed
  batches. Open the indicator even at 100% to review reports from this session. Use **Previous**
  and **Next** to switch reports.
- Closing the window or choosing **Quit** during an import or refresh opens a confirmation dialog.
  **Stop and quit** waits for any write in progress and keeps saved chapters. **Cancel**, Esc or
  closing the dialog keeps Reader open and lets the scan continue. If the scan completes while
  the dialog is open, the same dialog shows the result for three seconds before Reader quits.
  You can still cancel during that time. A failed scan never triggers automatic exit.
- One import runs at a time. **Add folder…** during an import opens the current report.
  Repeating a scan later adds new chapters. Previously imported paths keep their original owner,
  title and reading state, even when found from another root. Skipped files do not delete
  existing entries.

Library and Recently read use the same card layout. In the library, click the cover or title
to view chapters and their saved positions. **Continue reading** opens
the last-read chapter with the existing page, reading direction and spread mode.
Use **Toggle finished** for explicit completion; reaching the last page does not
mark a chapter finished automatically. Search by title or path, filter by reading or
availability status, and sort by title, last read or date added. When the search field contains
text, the **×** on the right clears the query and keeps the filter and sort order. Covers are loaded
in the background for at most 12 cards on the current shelf page.

**Rename** changes the library title only. **Remove from library** keeps files,
recent history, progress and completion marks. The next **Refresh** or **Add folder…**
restores the same book if the scan finds a readable chapter. Its existing files count as
known in the report. If you remove a book during a scan, it stays off the shelf for the
rest of that scan.

**Refresh** updates availability and reading progress while it scans the remembered folders
for new titles and chapters in the background. Opening Library only checks the existing shelf.

- Reader remembers each folder you import with **Add folder…** or **Scan / refresh…** in Settings,
  including empty folders.
- If the folder list is empty, **Refresh** uses the parent of every stored book path,
  including books you removed from the shelf.
  For example, if you rename `Manga/Series` to *My edition* on the shelf, Reader still scans
  `Manga`. Reader saves each distinct folder and scans it immediately. Once the list
  contains a folder, Refresh uses only the saved folders. Use **Add folder…** to include others.
  For a book consisting of loose images, the parent can also contain sibling folders.
- One progress indicator and report cover the entire scan. Reader counts overlapping folders once.
  On a volume where `Shelf` and `shelf` refer to the same folder, either spelling works. On a
  case-sensitive volume, Reader keeps the two folders separate.
- Reader skips folders behind symbolic links, disconnected drives and paths from another operating
  system. The report lists the unavailable paths. Reconnect a drive and click **Refresh** to retry.
- Missing chapters keep their saved progress. A folder can hold a chapter of one book
  and a separate series. Refresh keeps the chapters of those books separate.

Application reset in this version also clears the library, after confirmation, without deleting books.
The additive library tables use their own schema version (1). Reader schema 2 remains
compatible with Yonaka 0.9.0: older readers can still save settings, history and progress
without touching the library. Reset in an older reader clears only the data it knows
about; use this version to reset the library as well. The short-lived development
schema 3 is recognized by its structure and converted transactionally, preserving data;
unrecognized future schemas are never downgraded.

## Settings

Open **Options → Settings…** (Command+, on macOS, Ctrl+, elsewhere).
**Apply** saves changes; **OK** saves and closes; **Cancel** discards unapplied edits.

- **Appearance** defaults to System for new profiles. Reader keeps your saved theme on upgrade.
  System appearance is checked at startup and every five seconds on macOS, Windows and GNOME/Ubuntu.
  If detection is unavailable, Reader uses the last resolved palette or Ayu Dark on first launch.
  Choose Ayu Light or Ayu Dark to keep a fixed theme.
- **Reading:** default direction, single/two-page mode and scale for newly opened books,
  plus thumbnail visibility. Existing books retain saved direction and spread mode;
  these defaults do not overwrite their progress. Original size starts at 100%.
- **Library:** choose a folder and use **Scan / refresh…** to start the same background import.
  **Apply** alone saves the folder preference. Close Settings to keep reading while the import runs.
- **Data:** show/open the active folder or explicitly change it. An empty target receives
  the current profile; an existing SQLite profile is opened separately without merging.
  The reader closes after switching; launch it again. Books are never moved.

## Appearance and platform behavior

- Options → Theme offers System, Ayu Dark and Ayu Light.
- Both application themes use the [Ayu palette](https://github.com/ayu-theme/ayu-colors), implemented with FlatLaf.
- macOS uses the global screen menu and Command shortcuts.
- Windows and Linux use a menu inside the window, Control shortcuts, and native window decorations. Windows retains its system window controls and Alt+F4 behavior.
- The native title bar and macOS global menu follow the OS appearance; the theme selector colors the application content.
- Theme and scale preferences persist between launches in the local SQLite database.

## Known limitations

- Image rotation is not supported.

## Interface language

Choose a bundled or locally installed translation in **Options → Settings → Appearance → Language**. Apply changes the interface immediately and remembers your choice. Use **Settings → Translations** to create, edit, import or export a catalog. See the [translation guide](translations.md).
