package org.dustyroom.ui.support;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.support.LanguageFixture;
import org.dustyroom.ui.i18n.UiText;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;

public abstract class SwingFixture extends LanguageFixture {
    private SwingDefaults previous;

    @BeforeEach
    final void captureSwingDefaults() {
        previous = Edt.call(SwingDefaults::new);
    }

    protected static void selectLanguage(String id) {
        I18n.select(id);
        UiText.refresh();
    }

    @Override
    @AfterEach
    protected void restoreLanguage() {
        Edt.run(() -> {
            try (SwingDefaults defaults = previous) {
                super.restoreLanguage();
                if (defaults != null) {
                    UiText.refresh();
                }
            }
        });
    }
}
