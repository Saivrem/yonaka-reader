package org.dustyroom.ui.components;

import org.dustyroom.ui.support.commands.MenuFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.EnabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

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

    @ParameterizedTest(name = "Open Recent positions in {0}")
    @MethodSource("org.dustyroom.ui.support.library.RecentSeries#languages")
    void changingLanguageKeepsExternalAndLibraryPositionsOfTheSamePdfSelectable(String language) {
        showSplitFolder();

        switchMenuLanguage(language);

        checkSplitFolder(language);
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
