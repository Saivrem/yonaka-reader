package org.dustyroom.ui.support.commands;

import org.dustyroom.ui.support.SwingFixture;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.Action;
import javax.swing.KeyStroke;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public abstract class ActionFixture extends SwingFixture {
    private final List<String> invoked = new ArrayList<>();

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
}
