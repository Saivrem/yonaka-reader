package org.dustyroom.ui.support;

import lombok.Getter;
import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.i18n.Language;

import java.io.StringReader;
import javax.swing.JList;
import javax.swing.JSplitPane;
import javax.swing.JTextArea;

import static org.dustyroom.support.TestResources.json;
import static org.dustyroom.support.TestResources.text;
import static org.junit.jupiter.api.Assertions.assertEquals;

public final class TranslationDraft {
    @Getter
    private final Language original = I18n.parse(new StringReader(text("/ui/editor.json")));
    private final Language unchanged = json("/ui/editor.json", Language.class);
    private final Language expected = json("/ui/edited.json", Language.class);
    private JList<?> labels;
    private JTextArea value;

    public void editTitle(JSplitPane editor, String title, String replacement) {
        labels = Components.find(editor, JList.class).findFirst().orElseThrow();
        value = Components.find(editor, JTextArea.class)
                .filter(JTextArea::isEditable)
                .findFirst()
                .orElseThrow();
        assertEquals(0, labels.getSelectedIndex(), "Initial selection");
        assertEquals(title, labels.getSelectedValue());
        assertEquals(unchanged.getMessages().get("bookmarks.title"), value.getText());

        // Quoted CSV fields retain the checkout's line endings. Enter inserts LF in the editor.
        value.setText(replacement.replace("\r\n", "\n"));
    }

    public void visitUntranslatedLabel(String label) {
        select(label);
        assertEquals(label, value.getText());
    }

    public void returnToTitle(String title) {
        select(title);
        assertEquals(expected.getMessages().get("bookmarks.title"), value.getText());
    }

    public void checkResult(Language edited) {
        assertEquals(expected.getMessages(), edited.getMessages(), "Edited labels");
        assertEquals(expected, edited);
        assertEquals(unchanged, original, "Original catalog");
    }

    private void select(String label) {
        labels.setSelectedValue(label, true);
        assertEquals(label, labels.getSelectedValue());
    }
}
