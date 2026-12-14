package org.dustyroom.ui.i18n;

import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
import org.dustyroom.ui.support.WidgetLabels;
import org.junit.jupiter.api.Test;

import java.util.List;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.UIManager;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class UiTextTest extends SwingFixture {
    private final WidgetLabels[] languages = json("/ui/widgets.json", WidgetLabels[].class);
    private JButton open;
    private JCheckBox selected;
    private JLabel progress;

    @Test
    void existingWidgetsChangeLanguageAndKeepTheirState() {
        Edt.run(this::openWidgets);
        for (WidgetLabels language : languages) {
            Edt.run(() -> checkLanguage(language));
        }
        Edt.run(this::changeProgressAndReturnToEnglish);
    }

    private void openWidgets() {
        open = UiText.button("ui.open_a_book");
        selected = UiText.checkbox("ui.show_thumbnails", true);
        progress = UiText.label("reading.progress", 3, 10);
    }

    private void checkLanguage(WidgetLabels expected) {
        selectLanguage(expected.getLanguage());
        assertEquals(expected.getTexts(), List.of(open.getText(), progress.getText(),
                UIManager.getString("OptionPane.yesButtonText")), expected.getLanguage());
        assertTrue(selected.isSelected(), expected.getLanguage());
    }

    private void changeProgressAndReturnToEnglish() {
        UiText.text(progress, "reading.page", 5);
        selectLanguage("en-US");
        assertEquals("Page 5", progress.getText());
        assertEquals("Open a book", open.getText());
    }
}
