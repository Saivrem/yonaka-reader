package org.dustyroom.ui.support.commands;

import org.dustyroom.ui.actions.RunnableAction;
import org.dustyroom.ui.actions.ViewerActions;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.SwingFixture;

import java.awt.Container;
import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.swing.AbstractButton;
import javax.swing.Action;
import javax.swing.KeyStroke;

import static org.dustyroom.support.TestResources.json;

public abstract class CommandFixture extends SwingFixture {
    final CommandData commands = json("/ui/commands.json", CommandData.class);
    final List<String> invoked = new ArrayList<>();
    private final Map<String, Action> actions = new HashMap<>();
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
            action.putValue(Action.ACCELERATOR_KEY, KeyStroke.getKeyStroke(commands.getShortcuts().get(name)));
        }
        return action;
    }

    final AbstractButton button(Container panel, Action command) {
        return Components.find(panel, AbstractButton.class)
                .filter(item -> item.getAction() == command)
                .findFirst()
                .orElseThrow(() -> new AssertionError("Missing button for " + command.getValue(Action.ACTION_COMMAND_KEY)));
    }
}
