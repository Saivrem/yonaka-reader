package org.dustyroom.ui.settings;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
import org.dustyroom.ui.support.TranslationDraft;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class TranslationEditorTest extends SwingFixture {
    private final TranslationDraft draft = new TranslationDraft();

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/title-edit.csv")
    void switchingLabelsKeepsDraftEditsAndLeavesTheOriginalIntact(
            String example, String title, String untranslated, String replacement) {
        Edt.run(() -> {
            TranslationEditor editor = new TranslationEditor(draft.getOriginal());
            draft.editTitle(editor, title, replacement);
            draft.visitUntranslatedLabel(untranslated);
            draft.returnToTitle(title);
            draft.checkResult(editor.translation());
        });
    }
}
