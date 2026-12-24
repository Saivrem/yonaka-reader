package org.dustyroom.ui.components;

import org.dustyroom.ui.support.commands.ReaderFixture;
import org.dustyroom.ui.support.paint.PaintFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class ReaderUiTest extends ReaderFixture {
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
        showAndCheckToolbar("preview");
        showAndCheckToolbar("spread");
        showAndCheckToolbar("last");
    }

    @Test
    void homeSelectsRecentAndClearsTheLoadingState() {
        showWelcome();
        showLibrary();
        loadFromReaderAndReturnHome();
        checkWelcomeAcrossLanguages();
    }

    @Test
    void welcomeOpensWithTheSharedActionAndGivesWayToReader() {
        showWelcome();
        loadFromWelcomeAndShowReader();
    }

    @Test
    void imageSurfacePaintsTheCurrentThemeBackgroundEvenWithoutAnImage() {
        PaintFixture.checkThemeBackgrounds();
    }
}
