package org.dustyroom.ui.support.commands;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.ui.components.KeyBindings;
import org.dustyroom.ui.components.NavigationPanel;

import java.util.Arrays;
import java.util.List;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.JRootPane;
import javax.swing.KeyStroke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public abstract class ActionFixture extends CommandFixture {
    protected final LocalizedCommand library = commands.getLibraryCommand();

    protected Runnable callback(String id) {
        return () -> invoked.add(id);
    }

    protected KeyStroke accelerator(String shortcut) {
        if (shortcut == null) {
            return null;
        }
        KeyStroke key = KeyStroke.getKeyStroke(shortcut);
        assertNotNull(key, shortcut);
        return key;
    }

    protected void checkPresentation(Action action, String id, String title, String hint, String shortcut) {
        List<Object> values = Arrays.asList(action.getValue(Action.ACTION_COMMAND_KEY), action.getValue(Action.NAME),
                action.getValue(Action.SHORT_DESCRIPTION), action.getValue(Action.MNEMONIC_KEY),
                action.getValue(Action.ACCELERATOR_KEY));
        assertEquals(Arrays.asList(id, title, hint, null, accelerator(shortcut)), values);
    }

    protected void invoke(Action action, String expected) {
        assertEquals(List.of(), invoked, "Creating the action must not invoke its callback");
        action.actionPerformed(null);
        assertEquals(List.of(expected), invoked);
    }

    protected void checkLibraryHintAcrossLanguages(Action command) {
        actions.put(library.getId(), command);
        AbstractButton button = button(new NavigationPanel(viewer), command);
        KeyBindings bindings = new KeyBindings(viewer);
        bindings.apply(new JRootPane(), commands.getLibrary(), KeyBindings.Context.READING);

        KeyStroke shortcut = accelerator(library.getExpectedKey());
        assertEquals(shortcut, command.getValue(Action.ACCELERATOR_KEY));
        library.getHints().forEach((language, description) -> {
            if (!language.equals(I18n.language().getId())) {
                selectLanguage(language);
            }
            assertEquals(hint(description, shortcut), button.getToolTipText(), language);
        });
    }
}
