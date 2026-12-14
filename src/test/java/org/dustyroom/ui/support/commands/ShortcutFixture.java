package org.dustyroom.ui.support.commands;

import org.dustyroom.be.models.state.ThemeMode;
import org.dustyroom.ui.components.KeyBindings;
import org.dustyroom.ui.components.MenuBar;
import org.dustyroom.ui.components.NavigationPanel;
import org.dustyroom.ui.support.Edt;

import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.InputMap;
import javax.swing.JButton;
import javax.swing.JComponent;
import javax.swing.JMenuItem;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;

import static org.dustyroom.ui.components.KeyBindings.Context.READING;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;

public abstract class ShortcutFixture extends CommandFixture {
    private JRootPane root;
    private KeyBindings bindings;
    private JMenuItem shift;
    private JButton pairing;
    private JMenuItem next;
    private JMenuItem quit;

    protected void bindCommands() {
        Edt.run(() -> {
            root = new JRootPane();
            bindings = new KeyBindings(viewer);
            shift = new JMenuItem(viewer.shiftPairing());
            pairing = new JButton(viewer.shiftPairing());
            next = new JMenuItem(viewer.nextImage());
            quit = new JMenuItem(viewer.exit());
        });
    }

    protected void bindConflictingShortcut() {
        Edt.run(() -> viewer.shiftPairing().putValue(Action.ACCELERATOR_KEY, stroke("shift pressed P")));
        bindCommands();
        Edt.run(() -> bindings.apply(root, commands.getConflict(), READING));
    }

    protected void assignLibraryShortcutAndInvokeAllEntrypoints() {
        Edt.run(() -> {
            MenuBar bar = new MenuBar(viewer, ThemeMode.SYSTEM, _ -> true);
            JMenuItem item = bar.getMenu(0).getItem(3);
            AbstractButton toolbar = button(new NavigationPanel(viewer), viewer.library());
            bindings.apply(root, commands.getLibrary(), READING);

            checkMappings("library");
            KeyStroke shortcut = stroke("ctrl pressed L");
            assertSame(viewer.library(), item.getAction());
            assertEquals(shortcut, item.getAccelerator());
            assertEquals(hint("library", shortcut), toolbar.getToolTipText());
            Action command = assertMapped(shortcut, "library");
            item.doClick(0);
            toolbar.doClick(0);
            command.actionPerformed(null);
            assertEquals(commands.getLibraryInvocations(), invoked);
        });
    }

    protected void applyTypingShortcuts(KeyBindings.Context context) {
        Edt.run(() -> bindings.apply(root, commands.getTyping(), context));
    }

    protected void checkTypingShortcuts(KeyBindings.Context context) {
        Edt.run(() -> {
            String state = context.name();
            checkMappings(state);
            Map<String, String> expected = commands.getBindings().get(state);
            checkBinding(next, "ctrl shift LEFT", expected.get("ctrl shift LEFT"));
            checkBinding(quit, "Q", expected.get("Q"));
        });
    }

    protected void checkConflictWinner(boolean savedShortcut) {
        Edt.run(() -> {
            checkMappings(savedShortcut ? "saved" : "restored");
            KeyStroke chord = stroke("shift pressed P");
            assertMapped(chord, savedShortcut ? "openFile" : "shiftPairing");
            assertEquals(savedShortcut ? null : chord, shift.getAccelerator());
        });
    }

    protected void useDefaults() {
        Edt.run(() -> bindings.apply(root, Map.of(), READING));
    }

    protected void customizePairingAndDisableNextPage() {
        Edt.run(() -> bindings.apply(root, commands.getCustom(), READING));
    }

    protected void checkDefaultShortcuts() {
        Edt.run(() -> {
            checkMappings("defaults");
            assertNull(mapping(stroke("O")));
            assertNull(mapping(stroke("Q")));
            checkBinding(shift, "shift pressed J", null);
            assertEquals("shiftPairing", pairing.getToolTipText());
            assertMapped(stroke("RIGHT"), "nextImage");
            assertMapped(stroke("PAGE_DOWN"), "nextImage");
        });
    }

    protected void checkCustomizedShortcuts() {
        Edt.run(() -> {
            checkMappings("custom");
            checkBinding(shift, "shift pressed J", "shiftPairing");
            assertEquals(hint("shiftPairing", stroke("shift pressed J")), pairing.getToolTipText());
            assertNull(mapping(stroke("RIGHT")));
            assertNull(mapping(stroke("PAGE_DOWN")));
        });
    }

    private void checkBinding(JMenuItem item, String shortcut, String expected) {
        KeyStroke key = stroke(shortcut);
        if (expected == null) {
            assertNull(mapping(key), shortcut);
            assertNull(item.getAccelerator(), shortcut);
            return;
        }
        assertSame(assertMapped(key, expected), item.getAction());
        assertEquals(key, item.getAccelerator());
    }

    private void checkMappings(String state) {
        InputMap inputs = root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW);
        Map<String, String> expected = commands.getBindings().get(state);
        assertEquals(expected.size(), inputs.size(), state + " active shortcuts");
        expected.forEach((key, id) -> assertMapped(stroke(key), id));
    }

    private Action assertMapped(KeyStroke key, String id) {
        assertEquals(id, mapping(key), key.toString());
        Action mapped = root.getActionMap().get(id);
        assertSame(action(id), mapped, id);
        return mapped;
    }

    private Object mapping(KeyStroke key) {
        return root.getInputMap(JComponent.WHEN_IN_FOCUSED_WINDOW).get(key);
    }

    private static KeyStroke stroke(String text) {
        KeyStroke key = KeyStroke.getKeyStroke(text);
        assertNotNull(key, text);
        return key;
    }

    private static String hint(String name, KeyStroke key) {
        return "%s (%s+%s)".formatted(name, InputEvent.getModifiersExText(key.getModifiers()),
                KeyEvent.getKeyText(key.getKeyCode()));
    }
}
