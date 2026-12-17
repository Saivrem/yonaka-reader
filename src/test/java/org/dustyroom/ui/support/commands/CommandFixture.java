package org.dustyroom.ui.support.commands;

import org.dustyroom.ui.actions.RunnableAction;
import org.dustyroom.ui.actions.ViewerActions;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.SwingFixture;

import java.awt.Component;
import java.awt.Container;
import java.awt.event.InputEvent;
import java.awt.event.KeyEvent;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.KeyStroke;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertNotNull;

public abstract class CommandFixture extends SwingFixture {
    final CommandData commands = json("/ui/commands.json", CommandData.class);
    final List<String> invoked = new ArrayList<>();
    final Map<String, Action> actions = new HashMap<>();
    final ViewerActions viewer = (ViewerActions) Proxy.newProxyInstance(ViewerActions.class.getClassLoader(),
            new Class<?>[]{ViewerActions.class}, (_, method, _) -> action(method.getName()));

    final Action action(String name) {
        return actions.computeIfAbsent(name, this::create);
    }

    private Action create(String name) {
        String label = commands.getLabels().getOrDefault(name, name);
        Action action = new RunnableAction(label, () -> invoked.add(name));
        action.putValue(Action.ACTION_COMMAND_KEY, name);
        action.putValue(Action.SHORT_DESCRIPTION, name);
        if (commands.getShortcuts().containsKey(name)) {
            action.putValue(Action.ACCELERATOR_KEY, stroke(commands.getShortcuts().get(name)));
        }
        return action;
    }

    final AbstractButton button(Container panel, Action command) {
        return Components.find(panel, AbstractButton.class)
                .filter(item -> item.getAction() == command)
                .filter(CommandFixture::visible)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing visible button for " + command.getValue(Action.ACTION_COMMAND_KEY)));
    }

    static boolean visible(Component component) {
        // A headless component tree has no native window for isShowing().
        for (Component current = component; current != null; current = current.getParent()) {
            if (!current.isVisible()) {
                return false;
            }
        }
        return true;
    }

    static KeyStroke stroke(String text) {
        KeyStroke key = KeyStroke.getKeyStroke(text);
        assertNotNull(key, text);
        return key;
    }

    static String hint(String name, KeyStroke key) {
        return "%s (%s+%s)".formatted(name, InputEvent.getModifiersExText(key.getModifiers()),
                KeyEvent.getKeyText(key.getKeyCode()));
    }
}
