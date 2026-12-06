package org.dustyroom.ui.components;

import org.dustyroom.be.models.state.ThemeMode;
import org.dustyroom.ui.actions.ViewerActions;
import org.junit.jupiter.api.Test;

import javax.swing.*;
import java.awt.event.ActionEvent;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Arrays;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import java.util.stream.IntStream;
import java.util.stream.Stream;

import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.junit.jupiter.api.Assertions.*;

class MenuBarTest {

    private static Stream<String> allMenuLabels(MenuBar menuBar) {
        return IntStream.range(0, menuBar.getMenuCount())
                .mapToObj(menuBar::getMenu)
                .flatMap(menu -> Stream.concat(
                        Stream.of(menu.getText()),
                        Arrays.stream(menu.getMenuComponents())
                                .filter(JMenuItem.class::isInstance)
                                .map(JMenuItem.class::cast)
                                .map(JMenuItem::getText)));
    }

    @Test
    @DisabledOnOs(OS.MAC)
    void showsFullscreenWithItsConfiguredShortcutInViewMenu() {
        NoOpViewerActions actions = new NoOpViewerActions();
        MenuBar menuBar = new MenuBar(actions, ThemeMode.SYSTEM, _ -> true);
        JMenu view = menuBar.getMenu(1);
        JMenuItem fullscreen = view.getItem(view.getItemCount() - 1);

        assertInstanceOf(JCheckBoxMenuItem.class, fullscreen);
        assertSame(actions.toggleFullscreen(), fullscreen.getAction());
        KeyStroke shortcut = KeyStroke.getKeyStroke(KeyEvent.VK_F9, 0);
        actions.toggleFullscreen().putValue(Action.ACCELERATOR_KEY, shortcut);
        assertEquals(shortcut, fullscreen.getAccelerator());
    }

    @Test
    @EnabledOnOs(OS.MAC)
    void leavesFullscreenMenuItemToMacOS() {
        NoOpViewerActions actions = new NoOpViewerActions();
        MenuBar menuBar = new MenuBar(actions, ThemeMode.SYSTEM, _ -> true);

        assertFalse(allMenuLabels(menuBar).anyMatch("Fullscreen"::equals));
    }

    @Test
    void offersSystemAndBothApplicationThemes() {
        NoOpViewerActions actions = new NoOpViewerActions();
        MenuBar menuBar = new MenuBar(actions, ThemeMode.SYSTEM, _ -> true);

        assertEquals(6, menuBar.getMenuCount());
        assertFalse(allMenuLabels(menuBar).anyMatch("Color scheme"::equals));
        assertFalse(allMenuLabels(menuBar).anyMatch(label -> label.endsWith(" theme")));

        JMenu themeMenu = (JMenu) menuBar.getMenu(4).getItem(3);
        assertEquals("Theme", themeMenu.getText());
        assertEquals(3, themeMenu.getItemCount());
        assertTrue(themeMenu.getItem(0).isSelected());
        assertEquals("System", themeMenu.getItem(0).getText());
        assertEquals("Ayu Light", themeMenu.getItem(1).getText());

        assertEquals("Ayu Dark", themeMenu.getItem(2).getText());

        JMenuItem openItem = menuBar.getMenu(0).getItem(0);
        assertSame(actions.openFile(), openItem.getAction());
        assertEquals("Test Action", openItem.getText());
        assertEquals(actions.openFile().getValue(Action.ACCELERATOR_KEY), openItem.getAccelerator());
    }

    @Test
    void themeSelectionIsExclusiveAndRestoredAfterFailure() throws Exception {
        AtomicBoolean accept = new AtomicBoolean(true);
        AtomicReference<ThemeMode> requested = new AtomicReference<>();
        MenuBar menuBar = new MenuBar(new NoOpViewerActions(), ThemeMode.SYSTEM, theme -> {
            requested.set(theme);
            return accept.get();
        });
        JMenu themes = (JMenu) menuBar.getMenu(4).getItem(3);
        JMenuItem light = themes.getItem(1);
        JMenuItem dark = themes.getItem(2);

        SwingUtilities.invokeAndWait(() -> light.doClick(0));
        SwingUtilities.invokeAndWait(() -> {
            assertEquals(ThemeMode.LIGHT, requested.get());
            assertTrue(light.isSelected());
            accept.set(false);
            dark.doClick(0);
        });
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(light.isSelected());
            assertFalse(dark.isSelected());
            accept.set(true);
            dark.doClick(0);
        });
        SwingUtilities.invokeAndWait(() -> {
            assertTrue(dark.isSelected());
            assertFalse(light.isSelected());
        });
    }

    private static final class NoOpViewerActions implements ViewerActions {
        private final Action action = new AbstractAction("Test Action") {
            @Override
            public void actionPerformed(ActionEvent event) {
            }
        };

        private final Action fullscreen = new AbstractAction("Fullscreen") {
            @Override
            public void actionPerformed(ActionEvent event) {
            }
        };

        private NoOpViewerActions() {
            action.putValue(Action.ACCELERATOR_KEY,
                    KeyStroke.getKeyStroke(KeyEvent.VK_T, InputEvent.CTRL_DOWN_MASK));
        }

        @Override
        public Action addBookmark() {
            return action;
        }

        @Override
        public Action manageBookmarks() {
            return action;
        }

        @Override
        public Action openPageGrid() {
            return action;
        }

        @Override
        public Action toggleThumbnails() {
            return action;
        }

        @Override
        public Action home() {
            return action;
        }

        @Override
        public Action library() {
            return action;
        }

        public Action openFile() {
            return action;
        }

        @Override
        public Action exit() {
            return action;
        }

        @Override
        public Action fitHeight() {
            return action;
        }

        @Override
        public Action fitWidth() {
            return action;
        }

        @Override
        public Action fitScreen() {
            return action;
        }

        @Override
        public Action zoomIn() {
            return action;
        }

        @Override
        public Action zoomOut() {
            return action;
        }

        @Override
        public Action nextImage() {
            return action;
        }

        @Override
        public Action prevImage() {
            return action;
        }

        @Override
        public Action firstImage() {
            return action;
        }

        @Override
        public Action lastImage() {
            return action;
        }

        @Override
        public Action nextVolume() {
            return action;
        }

        @Override
        public Action prevVolume() {
            return action;
        }

        @Override
        public Action toggleFullscreen() {
            return fullscreen;
        }

        @Override
        public Action shiftPairing() {
            return action;
        }

        @Override
        public Action toggleTwoPageMode() {
            return action;
        }

        @Override
        public Action setComicsReadingMode() {
            return action;
        }

        @Override
        public Action setMangaReadingMode() {
            return action;
        }

        @Override
        public Action goToPage() {
            return action;
        }

        @Override
        public Action exitFullscreen() {
            return action;
        }

        @Override
        public Action settings() {
            return action;
        }

        public Action resetComicDatabase() {
            return action;
        }

        @Override
        public Action reportIssue() {
            return action;
        }

        @Override
        public Action showAbout() {
            return action;
        }
    }
}
