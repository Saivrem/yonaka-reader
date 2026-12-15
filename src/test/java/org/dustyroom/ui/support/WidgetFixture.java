package org.dustyroom.ui.support;

import org.dustyroom.ui.i18n.UiText;

import java.util.List;
import javax.swing.JButton;
import javax.swing.JCheckBox;
import javax.swing.JLabel;
import javax.swing.UIManager;

import static org.dustyroom.support.TestResources.json;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

public abstract class WidgetFixture extends SwingFixture {
    private final WidgetLabels[] languages = json("/ui/widgets.json", WidgetLabels[].class);
    private JButton open;
    private JCheckBox selected;
    private JLabel progress;

    protected void openWidgets() {
        Edt.run(() -> {
            open = UiText.button("ui.open_a_book");
            selected = UiText.checkbox("ui.show_thumbnails", true);
            progress = UiText.label("reading.progress", 3, 10);
        });
    }

    protected void cycleLanguages() {
        for (WidgetLabels language : languages) {
            Edt.run(() -> {
                selectLanguage(language.getLanguage());
                checkLabels(language.getTexts(), language.getLanguage());
            });
        }
    }

    protected void changeProgressAndReturnToEnglish() {
        WidgetLabels english = languages[0];
        Edt.run(() -> {
            UiText.text(progress, "reading.page", 5);
            selectLanguage(english.getLanguage());
            List<String> labels = english.getTexts();
            checkLabels(List.of(labels.getFirst(), english.getPage(), labels.get(2), labels.getLast()), "Updated page");
        });
    }

    private void checkLabels(List<String> expected, String message) {
        assertEquals(expected, List.of(open.getText(), progress.getText(),
                UIManager.getString("OptionPane.yesButtonText"), selected.getText()), message);
        assertTrue(selected.isSelected(), message);
    }
}
