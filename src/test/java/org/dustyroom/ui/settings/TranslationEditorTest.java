package org.dustyroom.ui.settings;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.i18n.Language;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.Edt;
import org.junit.jupiter.api.Test;

import java.io.StringReader;
import javax.swing.JList;
import javax.swing.JTextArea;

import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertEquals;

class TranslationEditorTest {
    private final Language original = read("/ui/editor.json");
    private final Language unchanged = read("/ui/editor.json");
    private final Language expected = read("/ui/edited.json");
    private TranslationEditor editor;
    private JList<?> labels;
    private JTextArea value;

    @Test
    void switchingLabelsKeepsDraftEditsAndLeavesTheOriginalIntact() {
        Edt.run(() -> {
            openDraft();
            editTitle();
            select("Add bookmark…");
            assertEquals("Add bookmark…", value.getText());
            select("Bookmarks");
            assertEquals(expected.getMessages().get("bookmarks.title"), value.getText());
            assertEquals(expected, editor.translation());
            assertEquals(unchanged, original);
        });
    }

    private static Language read(String path) {
        return I18n.parse(new StringReader(text(path)));
    }

    private void openDraft() {
        editor = new TranslationEditor(original);
        labels = Components.find(editor, JList.class).findFirst().orElseThrow();
        value = Components.find(editor, JTextArea.class)
                .filter(JTextArea::isEditable)
                .findFirst()
                .orElseThrow();
        select("Bookmarks");
        assertEquals("Original", value.getText());
    }

    private void editTitle() {
        value.setText("Edited\nline %1$s");
    }

    private void select(String label) {
        labels.setSelectedValue(label, true);
        assertEquals(label, labels.getSelectedValue());
    }
}
