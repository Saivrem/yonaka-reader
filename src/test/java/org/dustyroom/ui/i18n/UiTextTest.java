package org.dustyroom.ui.i18n;

import org.dustyroom.ui.support.WidgetFixture;
import org.junit.jupiter.api.Test;

class UiTextTest extends WidgetFixture {
    @Test
    void existingWidgetsChangeLanguageAndKeepTheirState() {
        openWidgets();
        cycleLanguages();
        changeProgressAndReturnToEnglish();
    }
}
