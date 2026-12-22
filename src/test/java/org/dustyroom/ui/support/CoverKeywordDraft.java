package org.dustyroom.ui.support;

import org.dustyroom.be.library.CoverKeywords;

import javax.swing.*;
import java.awt.Container;
import java.util.List;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public final class CoverKeywordDraft {
    private final Container panel;
    private final JList<?> words;
    private final JTextField entry;

    public CoverKeywordDraft(Container panel) {
        this.panel = panel;
        words = Components.find(panel, JList.class).findFirst().orElseThrow();
        entry = Components.find(panel, JTextField.class).findFirst().orElseThrow();
    }

    public void edit(int selected, String input, String action) {
        if (selected >= 0) {
            words.setSelectedIndex(selected);
        }
        entry.setText(input);
        if (action == null) {
            entry.postActionEvent();
        } else {
            JButton button = button(action);
            assertTrue(button.isEnabled(), action);
            button.doClick(0);
        }
    }

    public void expectKeywords(String expected, int selected, CoverKeywords result) {
        List<String> keywords = expected.lines().toList();
        ListModel<?> displayed = words.getModel();
        assertEquals(keywords, IntStream.range(0, displayed.getSize())
                                        .mapToObj(displayed::getElementAt)
                                        .toList());
        assertEquals(keywords, result.getValues());
        assertEquals(selected, words.getSelectedIndex());
        assertEquals(selected >= 0, button("−").isEnabled());
        assertEquals(selected > 0, button("↑").isEnabled());
        assertEquals(selected >= 0 && selected < keywords.size() - 1, button("↓").isEnabled());
        assertEquals("", entry.getText());
    }

    private JButton button(String text) {
        return Components.find(panel, JButton.class)
                         .filter(button -> text.equals(button.getText()))
                         .findFirst()
                         .orElseThrow();
    }
}
