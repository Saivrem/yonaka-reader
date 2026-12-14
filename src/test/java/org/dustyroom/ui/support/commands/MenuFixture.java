package org.dustyroom.ui.support.commands;

import org.dustyroom.be.models.state.ThemeMode;
import org.dustyroom.ui.components.MenuBar;
import org.dustyroom.ui.support.Edt;
import org.junit.jupiter.api.BeforeEach;

import java.util.Arrays;
import java.util.List;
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

    @BeforeEach
    final void openMenu() {
        Edt.run(() -> {
            bar = new MenuBar(viewer, ThemeMode.SYSTEM, theme -> {
                requested = theme;
                return accepted;
            });
            themes = (JMenu) bar.getMenu(4).getItem(3);
        });
    }

    protected void checkFullscreenShortcut() {
        Edt.run(() -> {
            JMenu view = bar.getMenu(1);
            JMenuItem fullscreen = view.getItem(view.getItemCount() - 1);
            assertInstanceOf(JCheckBoxMenuItem.class, fullscreen);
            assertSame(viewer.toggleFullscreen(), fullscreen.getAction());
            KeyStroke shortcut = KeyStroke.getKeyStroke("F9");
            viewer.toggleFullscreen().putValue(Action.ACCELERATOR_KEY, shortcut);
            assertEquals(shortcut, fullscreen.getAccelerator());
        });
    }

    protected void checkSystemFullscreen() {
        Edt.run(() -> assertFalse(items().anyMatch(item ->
                item.getAction() == viewer.toggleFullscreen() || "Fullscreen".equals(item.getText()))));
    }

    private Stream<JMenuItem> items() {
        return IntStream.range(0, bar.getMenuCount())
                .mapToObj(bar::getMenu)
                .flatMap(menu -> Stream.concat(Stream.of(menu), Arrays.stream(menu.getMenuComponents())
                        .filter(JMenuItem.class::isInstance)
                        .map(JMenuItem.class::cast)));
    }

    protected void checkThemeChoices() {
        Edt.run(() -> {
            assertEquals(6, bar.getMenuCount());
            assertFalse(items().anyMatch(item ->
                    "Color scheme".equals(item.getText()) || item.getText().endsWith(" theme")));
            assertEquals("Theme", themes.getText());
            assertEquals(commands.getThemes(), IntStream.range(0, themes.getItemCount())
                    .mapToObj(index -> themes.getItem(index).getText())
                    .toList());
            checkSelected(ThemeMode.SYSTEM);
        });
    }

    protected void checkOpenFileCommand() {
        Edt.run(() -> {
            JMenuItem open = bar.getMenu(0).getItem(0);
            assertSame(viewer.openFile(), open.getAction());
            assertEquals("Test Action", open.getText());
            assertEquals(KeyStroke.getKeyStroke("ctrl pressed O"), open.getAccelerator());
            open.doClick(0);
            assertEquals(List.of("openFile"), invoked);
        });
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
        Edt.run(() -> assertEquals(List.of(commands.getThemes().get(expected.ordinal())), IntStream.range(0, themes.getItemCount())
                .mapToObj(themes::getItem)
                .filter(JMenuItem::isSelected)
                .map(JMenuItem::getText)
                .toList()));
    }
}
