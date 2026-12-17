package org.dustyroom.ui.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.LibraryWork;
import org.dustyroom.ui.i18n.UiText;

import javax.swing.JDialog;
import javax.swing.JOptionPane;
import javax.swing.JTextField;
import java.awt.Component;
import java.nio.file.Path;

/** Changes to library identity or reading data always require an explicit choice. */
final class LibraryPrompt extends JOptionPane {
    private final String titleKey;
    private final String bookTitle;
    private final JTextField location;

    static LibraryPrompt remove(LibraryWork work) {
        return new LibraryPrompt("library.removeTitle", work.getTitle(), "library.remove",
                "ui.remove_from_library_label", null);
    }

    static LibraryPrompt reimport(LibraryWork work) {
        return new LibraryPrompt("library.reimportTitle", work.getTitle(), "library.reimportWarning",
                "library.reimport", null);
    }

    static LibraryPrompt copy(Path copy) {
        JTextField path = new JTextField(copy.toString(), 40);
        path.setEditable(false);
        path.setCaretPosition(path.getDocument().getLength());
        UiText.accessible(path, "library.copyPath");
        return new LibraryPrompt("library.copyTitle", null, "library.copyWarning", "library.addCopy", path);
    }

    private LibraryPrompt(String titleKey, String bookTitle, String messageKey, String actionKey, JTextField path) {
        this.titleKey = titleKey;
        this.bookTitle = bookTitle;
        location = path;
        setMessageType(WARNING_MESSAGE);
        UiText.bind(this, "contents", prompt -> {
            String message = I18n.text(messageKey);
            prompt.setMessage(prompt.location == null ? message : new Object[]{message, prompt.location});
            String cancel = I18n.text("ui.cancel");
            prompt.setInitialValue(cancel);
            prompt.setOptions(new Object[]{I18n.text(actionKey), cancel});
        });
    }

    boolean confirm(Component parent) {
        String key = titleKey;
        String title = bookTitle;
        JDialog dialog = createDialog(parent, null);
        try {
            UiText.bind(dialog, "title", target -> target.setTitle(I18n.text(key, title)));
            dialog.setVisible(true);
            return getOptions()[0] == getValue();
        } finally {
            dialog.dispose();
        }
    }
}
