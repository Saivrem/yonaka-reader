package org.dustyroom.ui.components;

import org.dustyroom.ui.support.commands.ReaderFixture;
import org.dustyroom.ui.support.motion.PageFixture;
import org.dustyroom.ui.support.paint.PaintFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class ReaderUiTest extends ReaderFixture {
    @Test
    void helpMenuExposesTheReportIssueAction() {
        checkReportIssueMenu();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/positions.csv")
    void completedLoadingRestoresPagePositionAcrossLanguageChanges(
            String example, int first, int last, int total, String label) {
        openToolbar();
        checkPositionAcrossLanguages(first, last, total, label);
    }

    @Test
    void toolbarFitsOneRowAtTheMinimumWindowWidth() {
        openToolbar();
        checkToolbarLayout();
    }

    @Test
    void toolbarTracksDisplayedPagesModesAndAvailability() {
        showAndCheckToolbar("empty");
        showAndCheckToolbar("spread");
        showAndCheckToolbar("last");
    }

    @Test
    void fileMenuExposesTheSharedLibraryAction() {
        checkLibraryMenu();
    }

    @Test
    void homeSelectsRecentAndClearsTheLoadingState() {
        showWelcome();
        showLibrary();
        loadFromReaderAndReturnHome();
    }

    @Test
    void welcomeOpensWithTheSharedActionAndGivesWayToReader() {
        showWelcome();
        loadFromWelcomeAndShowReader();
    }

    @Test
    void restoresLastPageFitAfterManualZoom() {
        PageFixture.checkManualZoomAcrossPages();
    }

    @Test
    void imageSurfacePaintsTheCurrentThemeBackgroundEvenWithoutAnImage() {
        PaintFixture.checkThemeBackgrounds();
    }
}
