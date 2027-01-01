# Reading and navigation

[Yonaka Reader](../README.md) · [Toolbar](../README.md#toolbar-controls) · [Shortcuts](#keyboard-shortcuts) · [Recent](#recently-read) · [Library](#library)

## Open a book

Choose **File → Open…** or drop one item into the window. Reader sorts pages naturally
(`2.jpg` before `10.jpg`) and finds images in nested ZIP and CBZ folders. Use an unlocked
copy of a password-protected PDF. Animated GIFs play on the page, including in spreads
and archives. Covers and thumbnails stay still. Reader does not rotate pages.

The way you open a book determines which volumes you can reach and where it appears on Home.

| Open | Pages and volumes you can reach | Folder used in Recent |
| --- | --- | --- |
| JPEG, PNG or GIF | The selected image and other images in its folder | Image folder |
| ZIP or CBZ of images | Both archive types in the same folder | Archive’s parent |
| ZIP or CBZ of chapters | Chapters in that archive | Outer archive |
| PDF | PDFs in the same folder | PDF’s parent |
| Folder | Compatible volumes in the folder and its immediate subfolders | Selected folder |
| Library book | Available chapters of the same kind in shelf order | Series folder, chapter container or standalone document’s parent |

Reader resumes the last volume you read through that folder if it’s still available.
Otherwise it checks documents in the selected folder, then its immediate subfolders
in natural order. Loose images supply pages only when the folder has no volumes.
For example, opening a folder with `001.png`, `2.pdf` and `10.pdf` starts at `2.pdf`.
Opening an image explicitly goes to that page. The starting volume determines
which formats you can visit.

## Chapter archives

Open the outer ZIP or CBZ as usual. Reader recognizes one or more chapter archives
at the root or in a single shared folder. Both layouts below give you one book,
two chapters in the order shown and a cover.

| Outer file | Contents |
| --- | --- |
| `Book.zip` | `logo.png`, `2.zip`, `10.cbz` |
| `Book.cbz` | `Book/logo.png`, `Book/2.zip`, `Book/10.cbz` |

Chapter archives take priority over images beside them, regardless of their names.
For example, in `Book.zip` containing `001.jpg` and `extras.zip`, Reader looks for
pages in `extras.zip`. Each chapter can have image subfolders. If it contains only
another ZIP, Reader reports that the chapter has no supported images. Opening
`extras.zip` separately makes it the outer archive.

Use `Shift+↑` and `Shift+↓` to change chapters. Opening the container directly keeps
navigation inside it. Entering from a neighboring image archive or the parent folder
lets you continue to other compatible volumes. Direct opening, folder opening and
Library keep separate positions, even when chapters reuse the same page names.

Library lists chapters from the outer ZIP directory. Reader extracts a chapter on demand
to read its pages or generate a preview. A damaged chapter can therefore appear in the list.
If a chapter fails to open, the previous one stays available.

## Switching volumes

Reader lists chapters in the series root first, then visits each subfolder in
natural order. For example, `5/01.zip` comes before `5.5/01.zip`. Within each folder,
Reader sorts ZIP, CBZ and PDF files by name without the final extension, so
`chapter_5.zip` comes before `chapter_5.5.zip`. The extension breaks ties.

Use `Shift+↑` or `Shift+↓` to go to the previous or next volume. Reader resumes a saved position
when available. **Previous Volume** starts an unread volume on its first page. Turning
back across a page boundary instead opens its last page or spread.

Two independent controls in **Settings → Reading** govern the ends of a book.

- **At the first or last page** stops by default. Choose **Wrap pages within the volume**
  to loop through its pages, or **Continue into the adjacent volume** to cross into another volume.
- **Wrap volumes** connects the last volume to the first in both directions. It applies
  to volume buttons and to page turns that cross volumes. With only one volume you stay in place.

## Spreads and thumbnails

Press `P` to pair pages at a common height. Choose `M` for right-to-left order or `C` for
left-to-right. Use `Shift+P` to leave the cover alone and pair pages 2–3, 4–5 and so on.
Landscape pages stand alone. Turning off the shift restores regular pairs after each landscape page.

Press `T` or click the sidebar handle to toggle thumbnails. For a full grid, press `Shift+G`
or choose **View → Grid**. Click a thumbnail or use the arrow keys and `Enter` to open a page.
`Esc` closes the grid without changing the page, even in fullscreen.

### Scrolling, zoom and panning

- Use `↑` and `↓` to scroll vertically, or `Shift+←` and `Shift+→` to scroll sideways.
  Hold a key to keep moving. Scrolling stops at the edge of the page or spread, even with
  wrapping enabled. The directions stay the same in manga and comics modes.
- Scroll vertically with the wheel or horizontally with `Shift` + wheel. Drag a magnified page
  with the left or middle button. Scrolling at an edge keeps the current page.
- When the whole page fits, swipe horizontally or drag with the left button to turn a page.
  Swipe right to advance in manga mode and left in comics mode.
- Zoom around the pointer with `Ctrl` + wheel, `Cmd` + wheel on macOS or a Mac trackpad pinch.
  The keyboard and toolbar zoom around the center. Manual zoom ranges from 5% to 2000%.
  A page turn restores the last fit mode. For pinch in a custom IDE launch, see [VM options](building.md#run).

## Keyboard shortcuts

`Cmd/Ctrl` means `Cmd` on macOS and `Ctrl` on Windows and Linux.

| Default keys | Action |
| --- | --- |
| `Cmd/Ctrl+O` | Open a file or folder |
| `Cmd/Ctrl+Shift+H` / `Cmd/Ctrl+Shift+L` | Home / Library |
| `Cmd/Ctrl+,` | Settings |
| `←` or `Page Up` / `→` or `Page Down` | Previous / next page or spread |
| `Home` / `End` | First / last page |
| `↑` / `↓` | Scroll up / down |
| `Shift+←` / `Shift+→` | Scroll left / right |
| `Shift+↑` / `Shift+↓` | Previous / next volume |
| `G` / `Shift+G` | Go to page / open grid |
| `T` | Toggle thumbnail sidebar |
| `H` / `W` / `S` | Fit height / width / window |
| `+` or `=` / `-` | Zoom in / out |
| `P` / `Shift+P` | Toggle spreads / shift pairing |
| `M` / `C` | Manga / comics |
| `Ctrl+Cmd+F` (macOS), `F11` (Windows/Linux) | Toggle fullscreen |
| `Esc` | Close the grid first, otherwise leave fullscreen |
| `Cmd+Q` (macOS), `Alt+F4` (Windows), `Ctrl+Q` (Linux) | Quit |

In **Settings → Shortcuts**, select an action and choose **Assign…**. Confirm to move
a key from another action. **Clear** removes all keys for the selected action.
**Restore defaults** resets the whole list. Save with **Apply** or **OK**.
Your saved shortcuts take priority over new defaults. Text fields keep their editing
keys and suspend reading shortcuts.

## Recently read

Switching to Home or Library saves your place and closes the book.
**Home** shows up to six cards, newest first. Each title has an icon and a label below it.
With **Group by folder** on, Reader groups the last 1,000 positions by full folder path
and source. Open `Books/Series/01.pdf` as a file, through `Series` and from Library
to see two cards. Opening the same PDF through `Books` adds a third card.

| Label | Icon | Saved positions |
| --- | --- | --- |
| Opened directly | Page | Opened as a **File** or through its **Folder** |
| From library | Books | Opened from **Library** |

Each position keeps its own page, reading direction and spread settings. Click a card
to resume its latest entry. For a library series, Home shows the cover of the volume
you’ll resume. The shelf keeps the series cover.

Choose **Chapters** to open or remove one position.
The opening method and page appear first. Hover for the full name and path.
If library chapters share a name, the book title and, when needed, a short ID distinguish them.

**File → Open Recent** shows the label beside each title and lists up to 20 positions
per group. Turn grouping off to see the six most recent individual entries.
The trash button removes **only that card’s entries**. Clearing **Opened directly**
leaves Library progress and bookmarks intact. [What gets deleted](storage.md#what-gets-deleted).

## Library

Choose **File → Library**, then **Add folder…**. The first import determines the shelf layout.
Adding an overlapping folder later keeps existing chapters with their books.

| Contents under the selected folder | Result |
| --- | --- |
| `A.pdf`, `B.pdf` | Two books, even if they share a Recent card |
| `01.jpg`, `02.png` | One book of loose pages |
| `Manga/Book.zip` containing `01.zip` and `02.cbz` | One book named **Book.zip** with two chapters |
| `Title/Vol 1/04.zip`, `Title/Vol 2/05.cbz` | One book named **Title** with two chapters. Select **Title** itself to make each volume a book. |

Reader scans the selected folder and two levels below it, skipping symbolic links.
Each recognized chapter container gets a separate card. A volume already owned by
a folder keeps that association when it still has its original image pages.
Keep PDFs and ordinary image archives in separate folders. ZIP and CBZ can mix.
Reader reports folders mixing PDF and ordinary archives, skips the affected files
and continues into eligible subfolders. Unsupported file types such as JSON and YAML
are left out of counts and reports.

### Cover search keywords

In **Settings → Library**, type a keyword and press **+** or Enter. Select a word
and use **−** to remove it or **↑** and **↓** to change its priority. **Restore defaults**
brings back `cover`, `logo`, `folder` and `обложка` in that order. Clear the list to
turn off filename matching. **Apply** or **OK** saves the list for future opens and
scans. Existing covers stay in place. Saving the list does not start a scan.

For example, if `Series` contains `logo.png`, `logo_low.png`, `01.zip` and `02.zip`,
opening the folder starts at `01.zip` or resumes the last chapter. Import its parent
to get one book with two chapters and `logo.png` as the cover.

Keywords only affect [cover selection](storage.md#cover-thumbnails). Changing them
leaves the chapter list and navigation intact. Images beside documents or above
volume folders can supply a cover. A folder of images alone keeps every page,
including the cover.

### Track an import

Read while the shelf fills. Click the top-right indicator for counts, skipped paths and
reasons. Reports remain available until you quit. **Stop import** keeps saved batches.
If you quit during a scan, choose **Stop and quit** to finish the current write and exit,
or **Cancel** to let the scan continue.

**Settings → Library → Scan / refresh…** starts an import using the saved keywords.
Only one scan runs at a time.

### Find and edit books

Search by title, description or path. **×** clears the query and keeps the filter and sort order.
Click a cover or title to see chapters. **Continue reading** resumes the last chapter.
Use **Toggle finished** to mark one complete. Reaching the last page leaves the mark unchanged.

**Edit book** lets you change the title, description and [cover](storage.md#cover-thumbnails).
From the shelf or the chapter list, **Choose image…** starts in the book’s root folder
or the folder containing a standalone PDF, ZIP or CBZ. If the folder is unavailable,
the picker opens in its usual location. Browse anywhere, preview your choice or
select **Use first page**. Only **Save** replaces the cover.

**Remove from library** deletes the book’s shelf data, including bookmarks. It leaves
your files and direct readings intact. A later scan can add the book back as unread.

### Refresh and reimport

Reader uses your saved shelf at startup. When you open Library or scroll, Reader
checks whether the books in view are available. Select **Unavailable** to check
the whole shelf for missing books or chapters.

Click **Refresh** to scan saved folders for new books and changes to existing ones.
If no folders are registered, Reader uses the parents of books still on the shelf.
During a scan, **Refresh** or **Add folder…** opens its report.

| What you see | What to do |
| --- | --- |
| **Unavailable** | Reconnect the drive and refresh. For a [moved book](storage.md#book-identity), add its new parent folder. |
| **Some chapters unavailable** | Open the chapter list from the cover and choose an available chapter. |
| **Reimport required** | Review added, changed or missing chapters. Even one new chapter requires confirmation. |
| **Add copy** | Give a duplicate its own identity and independent progress, or cancel to leave both copies alone. |

**Before confirming Reimport**, check the files on disk. The warning does not list missing
pages. Reader keeps your title, description
and cover. If every saved position and bookmark still resolves, Reader preserves progress.
If even one fails to match, confirming clears **all shelf progress, finished marks, history
and bookmarks for that book**. Cancelling or an incomplete scan preserves the original data.
Direct readings stay independent.

## Settings

Open **Options → Settings…**. **Apply** saves, **OK** saves and closes, and **Cancel**
discards unapplied changes.

- **Appearance** lets you choose a [language](translations.md). **Options → Theme** follows
  the system by default or stays on Ayu Light or Ayu Dark.
- **Reading** sets the initial direction, spread mode and scale. Saved directions and spreads take precedence.
- **Data** shows the active [profile](storage.md#switching-profiles) and lets you move or switch it.
