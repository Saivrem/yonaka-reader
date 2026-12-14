package org.dustyroom.ui.actions;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.commands.ActionFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import javax.swing.Action;

class DefaultViewerActionsTest extends ActionFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/open-command.csv")
    void actionCarriesPresentationAndKeyboardMetadata(String id, String name, String description, String shortcut,
                                                      String title, String hint, String expectedKey) {
        Edt.run(() -> {
            Action action = DefaultViewerActions.action(id, name, description, accelerator(shortcut), callback(id));
            checkPresentation(action, id, title, hint, expectedKey);
            invoke(action, id);
        });
    }

    @Test
    void libraryTooltipKeepsTheAssignedShortcutAcrossLanguageChanges() {
        Edt.run(() -> {
            Action command = DefaultViewerActions.action(library.getId(), library.getName(), library.getDescription(),
                    null, callback(library.getId()));
            checkLibraryHintAcrossLanguages(command);
        });
    }
}
