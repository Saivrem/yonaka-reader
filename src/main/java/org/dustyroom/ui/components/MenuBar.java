package org.dustyroom.ui.components;

import org.dustyroom.ui.i18n.UiText;
import org.dustyroom.ui.utils.PlatformUi;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.state.BookState;
import org.dustyroom.be.models.state.Bookmark;
import org.dustyroom.be.models.state.ThemeMode;
import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.ui.actions.ViewerActions;
import org.dustyroom.ui.listeners.MenuOpenListener;

import javax.swing.*;
import java.awt.event.KeyEvent;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;
import java.util.function.Predicate;

public class MenuBar extends JMenuBar {
    private final JMenu bookmarks = menu("bookmarks.title", KeyEvent.VK_B);
    private final ViewerActions actions;
    private final JMenuItem noBookmarks = new JMenuItem();
    private final JMenu recentMenu = menu("ui.open_recent", KeyEvent.VK_R);
    private final JMenuItem home;
    private final Map<ThemeMode, JRadioButtonMenuItem> themeItems = new EnumMap<>(ThemeMode.class);
    private ThemeMode selectedTheme;
    private Consumer<BookSelection> openRecent = _ -> {
    };
    private List<RecentBook> recentBooks = List.of();

    public MenuBar(ViewerActions actions, ThemeMode initialTheme, Predicate<ThemeMode> selectTheme) {
        this.actions = actions;
        UiText.text(noBookmarks, "bookmarks.empty");
        noBookmarks.setEnabled(false);
        showBookmarks(List.of(), _ -> {});
        selectedTheme = initialTheme;
        home = new JMenuItem(actions.home());
        home.setMnemonic(KeyEvent.VK_H);
        JMenu fileMenu = menu("ui.file", KeyEvent.VK_F);
        JMenu viewMenu = menu("ui.view", KeyEvent.VK_V);
        JMenu navigationMenu = menu("ui.navigation", KeyEvent.VK_N);
        JMenu optionsMenu = menu("ui.options", KeyEvent.VK_O);
        JMenu helpMenu = menu("ui.help", KeyEvent.VK_H);
        JMenu readingModeMenu = menu("ui.reading_mode", KeyEvent.VK_R);

        addActions(fileMenu, actions.openFile());
        fileMenu.add(recentMenu);
        fileMenu.add(home);
        addActions(fileMenu, actions.library());
        fileMenu.addSeparator();
        addActions(fileMenu, actions.exit());
        showRecentBooks(List.of());

        viewMenu.add(item(new JCheckBoxMenuItem(actions.toggleThumbnails())));
        JMenuItem grid = item(new JMenuItem(actions.openPageGrid()));
        grid.setIcon(new ReaderIcon(ReaderIconKind.PAGE_GRID, 16));
        viewMenu.add(grid);
        viewMenu.add(item(new JCheckBoxMenuItem(actions.shiftPairing())));
        viewMenu.addSeparator();
        addRadioActions(viewMenu, actions.fitHeight(), actions.fitWidth(), actions.fitScreen());
        viewMenu.addSeparator();
        addActions(viewMenu, actions.zoomIn(), actions.zoomOut());
        if (!PlatformUi.usesScreenMenuBar()) {
            viewMenu.addSeparator();
            viewMenu.add(item(new JCheckBoxMenuItem(actions.toggleFullscreen())));
        }

        addActions(navigationMenu,
                actions.nextImage(), actions.prevImage(), actions.firstImage(), actions.lastImage(),
                actions.prevVolume(), actions.nextVolume(), actions.goToPage());

        addRadioActions(readingModeMenu, actions.setComicsReadingMode(), actions.setMangaReadingMode());
        readingModeMenu.add(item(new JCheckBoxMenuItem(actions.toggleTwoPageMode())));

        addActions(optionsMenu, actions.settings());
        optionsMenu.addSeparator();

        optionsMenu.add(readingModeMenu);
        optionsMenu.add(themeMenu(selectTheme));

        addActions(helpMenu, actions.showAbout(), actions.reportIssue(), actions.translationGuide());
        helpMenu.addSeparator();
        addActions(helpMenu, actions.resetComicDatabase());

        add(fileMenu);
        add(viewMenu);
        add(navigationMenu);
        add(bookmarks);
        add(optionsMenu);
        add(helpMenu);
        UiText.bind(this, "recents", MenuBar::refreshLanguage);
    }

    public void showBookmarks(List<Bookmark> entries, Consumer<Bookmark> open) {
        bookmarks.removeAll();
        JMenuItem add = item(new JMenuItem(actions.addBookmark()));
        add.setIcon(new ReaderIcon(ReaderIconKind.ADD_BOOKMARK, 16));
        bookmarks.add(add);
        bookmarks.addSeparator();
        for (List<Bookmark> members : Bookmark.byWork(entries)) {
            Bookmark first = members.getFirst();
            JMenu group = new JMenu();
            group.putClientProperty("html.disable", true);
            group.setText(first.getWorkTitle());
            group.setToolTipText(first.getWorkPath());
            bookmarks.add(group);
            for (Bookmark bookmark : members) {
                JMenuItem entry = new JMenuItem();
                entry.putClientProperty("html.disable", true);
                entry.setText(bookmark.getName());
                entry.addActionListener(_ -> open.accept(bookmark));
                group.add(entry);
            }
        }
        if (entries.isEmpty()) {
            bookmarks.add(noBookmarks);
        }
        bookmarks.addSeparator();
        addActions(bookmarks, actions.manageBookmarks());
    }

    private void refreshLanguage() {
        recentMenu.removeAll();
        showRecentBooks(recentBooks);
    }

    private static JMenu menu(String name, int mnemonic) {
        JMenu menu = new JMenu();
        UiText.text(menu, name);
        menu.setMnemonic(mnemonic);
        return menu;
    }

    private static void addRadioActions(JMenu menu, Action... actions) {
        ButtonGroup group = new ButtonGroup();
        for (Action action : actions) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem(action);
            group.add(item);
            menu.add(item(item));
        }
    }

    private static JMenuItem item(JMenuItem item) {
        Object command = item.getAction().getValue(Action.ACTION_COMMAND_KEY);
        if (command instanceof String id) {
            int key = switch (id) {
                case "openFile", "zoomOut" -> KeyEvent.VK_O;
                case "exit" -> KeyEvent.VK_Q;
                case "fitHeight" -> KeyEvent.VK_H;
                case "fitWidth" -> KeyEvent.VK_W;
                case "fitScreen" -> KeyEvent.VK_S;
                case "zoomIn" -> KeyEvent.VK_I;
                case "nextImage" -> KeyEvent.VK_N;
                case "previousImage" -> KeyEvent.VK_P;
                case "firstImage", "toggleFullscreen" -> KeyEvent.VK_F;
                case "lastImage", "library" -> KeyEvent.VK_L;
                case "nextVolume" -> KeyEvent.VK_X;
                case "previousVolume" -> KeyEvent.VK_V;
                case "toggleTwoPageMode", "toggleThumbnails" -> KeyEvent.VK_T;
                case "comicsReadingMode" -> KeyEvent.VK_C;
                case "mangaReadingMode" -> KeyEvent.VK_M;
                case "goToPage", "openPageGrid" -> KeyEvent.VK_G;
                case "resetComicDatabase" -> KeyEvent.VK_R;
                case "showAbout" -> KeyEvent.VK_A;
                default -> 0;
            };
            item.setMnemonic(key);
        }
        return item;
    }

    private static void addActions(JMenu menu, Action... actions) {
        for (Action action : actions) {
            menu.add(item(new JMenuItem(action)));
        }
    }

    private JMenu themeMenu(Predicate<ThemeMode> selectTheme) {
        JMenu menu = menu("ui.theme", KeyEvent.VK_T);
        ButtonGroup group = new ButtonGroup();
        for (ThemeMode theme : ThemeMode.values()) {
            JRadioButtonMenuItem item = new JRadioButtonMenuItem();
            UiText.bind(item, "text", target -> target.setText(theme.getLabel()));
            item.setSelected(theme == selectedTheme);
            item.addActionListener(_ -> SwingUtilities.invokeLater(() -> {
                if (selectTheme.test(theme)) {
                    selectedTheme = theme;
                }
                // Also restore the previous selection if installation failed.
                showTheme(selectedTheme);
            }));
            group.add(item);
            themeItems.put(theme, item);
            menu.add(item);
        }
        return menu;
    }

    public void showTheme(ThemeMode theme) {
        selectedTheme = theme;
        themeItems.get(theme).setSelected(true);
    }

    public void setRecentHandlers(Consumer<BookSelection> open, Runnable refresh) {
        openRecent = open;

        recentMenu.addMenuListener(new MenuOpenListener(refresh));
    }

    public void showRecentBooks(List<RecentBook> books) {
        boolean unchanged = books.size() == recentBooks.size();
        for (int i = 0; unchanged && i < books.size(); i++) {
            unchanged = books.get(i).isAvailable() == recentBooks.get(i).isAvailable()
                    && books.get(i).getChapters().equals(recentBooks.get(i).getChapters())
                    && books.get(i).getOwners().equals(recentBooks.get(i).getOwners())
                    && books.get(i).isSharedPath() == recentBooks.get(i).isSharedPath()
                    && books.get(i).isSplitFolder() == recentBooks.get(i).isSplitFolder();
        }
        if (unchanged && recentMenu.getItemCount() > 0) {
            return;
        }
        recentBooks = List.copyOf(books);
        recentMenu.removeAll();
        if (books.isEmpty()) {
            JMenuItem empty = new JMenuItem(I18n.text("ui.no_recently_read_books"));
            empty.setEnabled(false);
            recentMenu.add(empty);
        }
        for (RecentBook book : books) {
            BookState latest = book.getState();
            JMenuItem item = recentItem(book, latest);
            if (book.getChapters().size() > 1) {
                JMenu group = new JMenu();
                group.putClientProperty("html.disable", true);
                group.setText(book.getEntryTitle());
                group.setIcon(item.getIcon());
                group.setToolTipText(item.getToolTipText());
                item.setText(I18n.text("recent.menuContinue", item.getText()));
                group.add(item);
                group.addSeparator();
                for (BookState chapter : book.menuChapters()) {
                    group.add(recentItem(book, chapter));
                }
                recentMenu.add(group);
            } else {
                String status = book.isAvailable() ? "" : I18n.text("recent.unavailable");
                item.setText(I18n.text("recent.menuEntry", book.getEntryTitle(), book.getProgress(), status));
                recentMenu.add(item);
            }
        }
    }

    private JMenuItem recentItem(RecentBook book, BookState chapter) {
        JMenuItem item = new JMenuItem();
        item.putClientProperty("html.disable", true);
        ReaderIcon icon = ReaderIcon.forOpening(chapter.getTarget());
        item.setIcon(icon);
        item.setDisabledIcon(icon);
        String progress = book.chapterProgress(chapter);
        item.setText(progress);
        item.setToolTipText(RecentBook.chapterHint(progress, chapter));
        item.setEnabled(book.canSelect(chapter));
        item.addActionListener(_ -> openRecent.accept(book.selection(chapter)));
        return item;
    }
}
