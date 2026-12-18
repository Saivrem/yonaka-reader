package org.dustyroom.ui.support.commands;

import org.dustyroom.be.models.state.BookSelection;
import org.dustyroom.be.models.state.ThemeMode;
import org.dustyroom.ui.components.MenuBar;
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
            assertEquals(series.getTarget().getSourceId(), item.getToolTipText());
            item.doClick(0);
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
        Edt.run(() -> assertEquals(series.getRenamedGroup(), recentEntry().getText()));
        checkEntries(series.getEntries(), series.getSelections());
    }

    protected final void showSharedFolder() {
        Edt.run(() -> bar.showRecentBooks(List.of(series.sharedFolder())));
    }

    protected final void switchMenuLanguage(String language) {
        Edt.run(() -> selectLanguage(language));
    }

    protected final void checkSharedFolder(String language) {
        checkEntries(series.getContextEntries().get(language), series.getContextSelections());
    }

    private void checkEntries(List<String> labels, List<BookSelection> selections) {
        Edt.run(() -> {
            JMenu group = assertInstanceOf(JMenu.class, recentEntry());
            List<String> entries = new ArrayList<>();
            for (int index = 0; index < group.getItemCount(); index++) {
                JMenuItem item = group.getItem(index);
                if (item == null) {
                    entries.add(null);
                } else {
                    entries.add(item.getText());
                    item.doClick(0);
                }
            }
            assertEquals(labels, entries);
            assertEquals(selections, opened);
        });
    }

    private JMenuItem recentEntry() {
        JMenu recent = assertInstanceOf(JMenu.class, bar.getMenu(0).getItem(1));
        assertEquals(1, recent.getItemCount());
        return recent.getItem(0);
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
