package org.dustyroom.ui.support.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.ui.support.Components;
import org.dustyroom.ui.support.SwingFixture;

import javax.swing.JButton;
import javax.swing.JOptionPane;
import javax.swing.JTextField;
import java.nio.file.Path;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertSame;

public abstract class LibraryPromptFixture extends SwingFixture {
    protected final LibraryWork book = json("/ui/library-interrupted.json", LibrarySnapshot.class).getWorks().getLast();
    protected final Path copy = Path.of(book.getRoot());

    protected void checkChoice(JOptionPane prompt, String action, String cancel, boolean accept) {
        assertEquals(JOptionPane.WARNING_MESSAGE, prompt.getMessageType());
        assertArrayEquals(new Object[]{action, cancel}, prompt.getOptions());
        assertEquals(cancel, prompt.getInitialValue());
        assertSame(JOptionPane.UNINITIALIZED_VALUE, prompt.getValue());
        checkMessage(prompt, action);

        String choice = accept ? action : cancel;
        JButton button = Components
                .find(prompt, JButton.class)
                .filter(item -> choice.equals(item.getText()))
                .findFirst()
                .orElseThrow();
        button.doClick(0);
        assertSame(prompt.getOptions()[accept ? 0 : 1], prompt.getValue());
    }

    private void checkMessage(JOptionPane prompt, String action) {
        if (action.equals(I18n.text("library.addCopy"))) {
            Object[] message = (Object[]) prompt.getMessage();
            assertEquals(2, message.length);
            assertEquals(I18n.text("library.copyWarning"), message[0]);
            JTextField path = (JTextField) message[1];
            assertEquals(copy.toString(), path.getText());
            assertEquals(I18n.text("library.copyPath"), path.getAccessibleContext().getAccessibleName());
            assertFalse(path.isEditable());
        } else {
            String key = action.equals(I18n.text("library.reimport")) ? "library.reimportWarning" : "library.remove";
            assertEquals(I18n.text(key), prompt.getMessage());
        }
    }
}
