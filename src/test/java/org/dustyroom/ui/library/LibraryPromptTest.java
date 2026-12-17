package org.dustyroom.ui.library;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.LibraryPromptFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class LibraryPromptTest extends LibraryPromptFixture {
    @ParameterizedTest(name = "{0} defaults to {3} in {1}")
    @CsvFileSource(resources = "/ui/library-prompts.csv")
    void changesRequireAnExplicitChoiceAfterSwitchingLanguage(String operation, String language, String action,
                                                             String cancel, boolean accept) {
        Edt.run(() -> {
            LibraryPrompt prompt = prompt(operation);
            selectLanguage(language);

            checkChoice(prompt, action, cancel, accept);
        });
    }

    private LibraryPrompt prompt(String operation) {
        return switch (operation) {
            case "remove" -> LibraryPrompt.remove(book);
            case "reimport" -> LibraryPrompt.reimport(book);
            case "copy" -> LibraryPrompt.copy(copy);
            default -> throw new AssertionError(operation);
        };
    }
}
