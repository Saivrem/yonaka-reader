package org.dustyroom.ui.components;

import org.dustyroom.ui.support.commands.MenuFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;

import static org.dustyroom.be.models.state.ThemeMode.DARK;
import static org.dustyroom.be.models.state.ThemeMode.LIGHT;
import static org.dustyroom.be.models.state.ThemeMode.SYSTEM;

class MenuBarTest extends MenuFixture {
    @Test
    @DisabledOnOs(OS.MAC)
    void showsFullscreenWithItsConfiguredShortcutInViewMenu() {
        checkFullscreenShortcut();
    }

    @Test
    @EnabledOnOs(OS.MAC)
    void leavesFullscreenMenuItemToMacOS() {
        checkSystemFullscreen();
    }

    @Test
    void fileMenuInvokesTheOpenCommand() {
        checkOpenFileCommand();
    }

    @Test
    void aSingleRecentChapterIdentifiesBothTheSeriesAndTheVolume() {
        showSingleChapter();

        checkSingleChapter();
    }

    @Test
    void renamedRecentSeriesDistinguishesSameNamedChaptersInTwoVolumes() {
        renameRecentSeries();

        checkRenamedSeries();
    }

    @Test
    void themeSelectionIsExclusiveAndRestoredAfterFailure() {
        checkSelected(SYSTEM);
        chooseTheme(LIGHT, true);
        checkSelected(LIGHT);
        chooseTheme(DARK, false);
        checkSelected(LIGHT);
        chooseTheme(DARK, true);
        checkSelected(DARK);
    }
}
