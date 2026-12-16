package org.dustyroom.ui.support.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.ui.support.SwingFixture;

import javax.swing.JButton;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import java.util.List;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertSame;

public abstract class ImportExitFixture extends SwingFixture {
    protected final List<ScanProgress> skippedFolder =
            List.of(json("/storage/library/scan-refresh-offline.json", ScanProgress[].class));

    protected final void checkQuestionIn(JOptionPane prompt, String language, String key) {
        selectLanguage(language);
        assertEquals(JOptionPane.QUESTION_MESSAGE, prompt.getMessageType());
        checkContents(prompt, key, "import.stopAndQuit");
    }

    protected final void checkResult(JOptionPane prompt, String key, int type) {
        assertEquals(type, prompt.getMessageType());
        checkContents(prompt, key, "ui.quit");
    }

    protected final void checkChoice(JOptionPane prompt, int choice) {
        assertEquals(choice, prompt.getValue());
    }

    private void checkContents(JOptionPane prompt, String message, String action) {
        Object[] lines = (Object[]) prompt.getMessage();
        assertEquals(2, lines.length);
        assertEquals(I18n.text(message), ((JLabel) lines[0]).getText());
        assertEquals(I18n.text("import.savedChapters"), ((JLabel) lines[1]).getText());
        Object[] buttons = prompt.getOptions();
        assertEquals(2, buttons.length);
        assertEquals(I18n.text(action), ((JButton) buttons[0]).getText());
        assertEquals(I18n.text("ui.cancel"), ((JButton) buttons[1]).getText());
        assertSame(buttons[1], prompt.getInitialValue());
        assertSame(JOptionPane.UNINITIALIZED_VALUE, prompt.getValue());
    }

    protected final void click(JOptionPane prompt, String button) {
        for (Object option : prompt.getOptions()) {
            if (option instanceof JButton choice && choice.getText().equals(I18n.text(button))) {
                choice.doClick(0);
                return;
            }
        }
        throw new AssertionError("Missing button " + button);
    }
}
