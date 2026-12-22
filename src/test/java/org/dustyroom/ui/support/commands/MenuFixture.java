package org.dustyroom.ui.support.commands;

import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.ThemeMode;
import org.dustyroom.ui.components.MenuBar;
import org.dustyroom.ui.components.ReaderIcon;
import org.dustyroom.ui.components.ReaderIconKind;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.RecentSeries;
import org.junit.jupiter.api.BeforeEach;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.IntStream;
import java.util.stream.Stream;
import javax.swing.Action;
import javax.swing.JCheckBoxMenuItem;
import javax.swing.JMenu;
import javax.swing.JMenuItem;
import javax.swing.KeyStroke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertSame;

public abstract class MenuFixture extends CommandFixture {
    private MenuBar bar;
    private JMenu themes;
    private ThemeMode requested;
    private boolean accepted;
    private final RecentSeries series = RecentSeries.load();
    private final List<BookSelection> opened = new ArrayList<>();

    @BeforeEach
    final void openMenu() {
        Edt.run(() -> {
            bar = new MenuBar(viewer, ThemeMode.SYSTEM, theme -> {
                requested = theme;
                return accepted;
            });
            themes = (JMenu) bar.getMenu(4).getItem(3);
            bar.setRecentHandlers(opened::add, () -> {});
        });
    }

    protected void checkFullscreenShortcut() {
        Edt.run(() -> {
            checkStructure(true);
            JMenu view = bar.getMenu(1);
            JMenuItem fullscreen = view.getItem(view.getItemCount() - 1);
            assertInstanceOf(JCheckBoxMenuItem.class, fullscreen);
            assertSame(viewer.toggleFullscreen(), fullscreen.getAction());
            KeyStroke shortcut = stroke(commands.getFullscreenKey());
            viewer.toggleFullscreen().putValue(Action.ACCELERATOR_KEY, shortcut);
            assertEquals(shortcut, fullscreen.getAccelerator());
        });
    }

    protected void checkSystemFullscreen() {
        Edt.run(() -> {
            checkStructure(false);
            assertFalse(items().anyMatch(item ->
                    item.getAction() == viewer.toggleFullscreen() || "Fullscreen".equals(item.getText())));
        });
    }

    private void checkStructure(boolean withFullscreen) {
        Map<String, List<MenuEntry>> expected = new LinkedHashMap<>(commands.getMenus());
        if (withFullscreen) {
            List<MenuEntry> view = new ArrayList<>(expected.get("View"));
            view.addAll(commands.getFullscreenItems());
            expected.put("View", view);
        }

        List<String> headings = new ArrayList<>();
        Map<String, List<MenuEntry>> actual = new LinkedHashMap<>();
        for (int i = 0; i < bar.getMenuCount(); i++) {
            JMenu menu = bar.getMenu(i);
            headings.add(menu.getText());
            collectItems(menu, actual);
        }
        assertEquals(commands.getTopLevel(), headings);
        assertEquals(expected, actual, "Menu actions and separators");
    }

    private void collectItems(JMenu menu, Map<String, List<MenuEntry>> snapshot) {
        List<MenuEntry> entries = new ArrayList<>();
        snapshot.put(menu.getText(), entries);
        for (int index = 0; index < menu.getItemCount(); index++) {
            JMenuItem item = menu.getItem(index);
            if (item == null) {
                entries.add(null);
            } else if (item.getAction() != null) {
                String id = (String) item.getAction().getValue(Action.ACTION_COMMAND_KEY);
                assertSame(action(id), item.getAction(), id);
                entries.add(new MenuEntry(id, null));
            } else {
                entries.add(new MenuEntry(null, item.getText()));
                if (item instanceof JMenu submenu) {
                    collectItems(submenu, snapshot);
                }
            }
        }
    }

    private Stream<JMenuItem> items() {
        return IntStream.range(0, bar.getMenuCount())
                .mapToObj(bar::getMenu)
                .flatMap(menu -> Stream.concat(Stream.of(menu), Arrays.stream(menu.getMenuComponents())
                        .filter(JMenuItem.class::isInstance)
                        .map(JMenuItem.class::cast)));
    }

    protected void checkOpenFileCommand() {
        Edt.run(() -> {
            JMenuItem open = bar.getMenu(0).getItem(0);
            assertSame(viewer.openFile(), open.getAction());
            assertEquals(commands.getOpenTitle(), open.getText());
            assertEquals(stroke(commands.getOpenKey()), open.getAccelerator());
            open.doClick(0);
            assertEquals(commands.getOpenInvocations(), invoked);
        });
    }

    protected final void showSingleChapter() {
        Edt.run(() -> bar.showRecentBooks(List.of(series.oneChapter())));
    }

    protected final void checkSingleChapter() {
        Edt.run(() -> {
            JMenuItem item = recentEntry();
            assertEquals(series.getSingleEntry(), item.getText());
            selectEntry(item, ReaderIconKind.LIBRARY, series.getChapterHints().getFirst());
            assertEquals(List.of(new BookSelection(series.getTarget(), null)), opened);
        });
    }

    protected final void renameRecentSeries() {
        Edt.run(() -> {
            bar.showRecentBooks(List.of(series.original()));
            assertEquals(series.getOriginalGroup(), recentEntry().getText());
            bar.showRecentBooks(List.of(series.renamed()));
        });
    }

    protected final void checkRenamedSeries() {
        Edt.run(() -> {
            JMenu group = assertInstanceOf(JMenu.class, recentEntry());
            assertEquals(series.getRenamedGroup(), group.getText());
            checkEntries(group, ReaderIconKind.LIBRARY, series.getEntries(), series.getChapterHints());
            assertEquals(series.getSelections(), opened);
        });
    }

    protected final void showSplitFolder() {
        Edt.run(() -> bar.showRecentBooks(series.sameFolder()));
    }

    protected final void switchMenuLanguage(String language) {
        Edt.run(() -> selectLanguage(language));
    }

    protected final void checkSplitFolder(String language) {
        Edt.run(() -> {
            JMenu recent = recentMenu(2);
            JMenu external = assertInstanceOf(JMenu.class, recent.getItem(0));
            assertEquals(series.getExternalGroup().get(language), external.getText());
            checkEntries(external, ReaderIconKind.FILE, series.getContextEntries().get(language),
                    series.getExternalHints().get(language));

            JMenuItem library = recent.getItem(1);
            assertEquals(series.getLibraryEntry().get(language), library.getText());
            selectEntry(library, ReaderIconKind.LIBRARY, series.getLibraryHint().get(language));
            assertEquals(series.getContextSelections(), opened);
        });
    }

    private void checkEntries(JMenu group, ReaderIconKind icon, List<String> labels, List<String> hints) {
        checkOpening(group, icon, hints.getFirst());
        List<String> entries = IntStream.range(0, group.getItemCount())
                                        .mapToObj(group::getItem)
                                        .map(item -> item == null ? null : item.getText())
                                        .toList();
        assertEquals(labels, entries, group.getText());

        selectEntry(group.getItem(0), icon, hints.getFirst());
        // The chapter list starts after Continue and its separator.
        for (int chapter = 0; chapter < hints.size(); chapter++) {
            selectEntry(group.getItem(chapter + 2), icon, hints.get(chapter));
        }
    }

    private static void selectEntry(JMenuItem item, ReaderIconKind icon, String hint) {
        checkOpening(item, icon, hint);
        item.doClick(0);
    }

    private static void checkOpening(JMenuItem item, ReaderIconKind kind, String hint) {
        String title = item.getText();
        assertEquals(kind, assertInstanceOf(ReaderIcon.class, item.getIcon(), title).kind(), title);
        assertEquals(hint, item.getToolTipText(), title);
    }

    private JMenuItem recentEntry() {
        return recentMenu(1).getItem(0);
    }

    private JMenu recentMenu(int expectedSize) {
        JMenu recent = assertInstanceOf(JMenu.class, bar.getMenu(0).getItem(1));
        assertEquals(expectedSize, recent.getItemCount());
        return recent;
    }

    protected void chooseTheme(ThemeMode choice, boolean accept) {
        Edt.run(() -> {
            requested = null;
            accepted = accept;
            themes.getItem(choice.ordinal()).doClick(0);
        });
        // MenuBar defers the callback and the rollback until the click has finished.
        Edt.run(() -> assertEquals(choice, requested));
    }

    protected void checkSelected(ThemeMode expected) {
        String label = commands.getMenus().get("Theme").get(expected.ordinal()).getText();
        Edt.run(() -> {
            List<String> selected = IntStream.range(0, themes.getItemCount())
                                             .mapToObj(themes::getItem)
                                             .filter(JMenuItem::isSelected)
                                             .map(JMenuItem::getText)
                                             .toList();
            assertEquals(List.of(label), selected);
        });
    }
}
