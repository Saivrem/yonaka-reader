package org.dustyroom.ui.utils;

import org.dustyroom.ui.support.ThemeFixture;
import org.junit.jupiter.api.Test;

import static org.dustyroom.be.models.state.ViewerTheme.DARK;
import static org.dustyroom.be.models.state.ViewerTheme.LIGHT;

class UiUtilsTest extends ThemeFixture {
    @Test
    void switchesBothThemesAndUpdatesExistingComponents() {
        openInDarkTheme();
        switchTheme(LIGHT);
        switchTheme(DARK);
    }

    @Test
    void failedThemeSetupRestoresSwingDefaults() {
        customizeSwingDefaults();
        failAfterSwitchingTheme();
        checkRestoredDefaults();
    }
}
