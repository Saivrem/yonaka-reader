package org.dustyroom.ui.actions;

import org.dustyroom.support.LanguageFixture;
import org.dustyroom.ui.support.Edt;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import javax.swing.Action;
import javax.swing.KeyStroke;

import static org.junit.jupiter.api.Assertions.assertEquals;

class DefaultViewerActionsTest extends LanguageFixture {
    private final List<String> invoked = new ArrayList<>();

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/open-command.csv")
    void actionCarriesPresentationAndKeyboardMetadata(String id, String name, String description, String shortcut,
                                                      String title, String hint) {
        Edt.run(() -> {
            KeyStroke key = KeyStroke.getKeyStroke(shortcut);
            Action action = DefaultViewerActions.action(id, name, description, key, () -> invoked.add(id));
            assertEquals(Arrays.asList(id, title, hint, null, key), presentation(action));
            action.actionPerformed(null);
            assertEquals(List.of(id), invoked);
        });
    }

    private List<Object> presentation(Action action) {
        return Arrays.asList(action.getValue(Action.ACTION_COMMAND_KEY), action.getValue(Action.NAME),
                action.getValue(Action.SHORT_DESCRIPTION), action.getValue(Action.MNEMONIC_KEY),
                action.getValue(Action.ACCELERATOR_KEY));
    }
}
