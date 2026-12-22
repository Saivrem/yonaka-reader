package org.dustyroom.ui.components;

import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.ui.support.library.RecentFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

class RecentBooksPanelTest extends RecentFixture {
    @ParameterizedTest(name = "Group by folder in {0}")
    @CsvFileSource(resources = "/ui/recent-grouping.csv")
    void changingLanguageUpdatesTheGroupingLabelAndKeepsTheSelection(String language, String label) {
        disableGrouping();

        changeLanguage(language);

        expectGroupingOff(label);
    }

    @ParameterizedTest(name = "Recent card sources in {0}")
    @MethodSource("org.dustyroom.ui.support.library.RecentSeries#languages")
    void changingLanguageDistinguishesTheTwoCardsForOneFolder(String language) {
        showSplitFolder();

        changeLanguage(language);

        checkSplitCards(language);
    }

    @Test
    void clickingEachSourceLabelResumesItsOwnPosition() {
        showSplitFolder();

        clickSourceLabels();

        checkResumedSelections();
    }

    @Test
    void eachTrashButtonClearsOnlyItsOwnGroupInTheSameFolder() {
        showSplitFolder();

        removeSplitCards();

        checkSeparateRemovals();
    }

    @Test
    void samePathCanResumeOrClearOnlyTheSelectedReadingContext() {
        showSameFileAndChapter();

        checkSeparateTargets();
    }

    @Test
    void aDirectArchiveIsDistinguishableFromTheSameVolumeOpenedThroughAFolder() {
        showSameFileAndFolder();

        checkFileAndFolderTargets();
    }

    @Test
    void oneReadChapterUsesTheSeriesTitleAndVolume() {
        showOneVolume();

        checkResumeTarget();
    }

    @Test
    void renamingASeriesUpdatesItsCardWithoutChangingTheResumeTarget() {
        renameSeries();

        checkResumeTarget();
    }

    @Test
    void refreshingHistoryKeepsTheVisibleCoverWhileTheSameVolumeLoads() {
        showCoveredVolume();

        refreshVolume();

        expectOriginalCover();
    }

    @Test
    void aNewThumbnailIdClearsTheCoverWhileTheSameVolumeReloads() {
        showCoveredVolume();

        refreshWithNewThumbnail();

        expectCoverPlaceholder();
    }

    @Test
    void aCompletedLookupWithoutAnImageClearsThePreviousCover() {
        showCoveredVolume();
        RecentBook pending = refreshVolume();
        expectOriginalCover();

        completeWithoutCover(pending);

        expectCoverPlaceholder();
    }

    @Test
    void addingADirectReadingKeepsThePreviewOnlyOnTheMatchingLibraryCard() {
        showCoveredVolume();

        addDirectReadingFirst();

        expectOnlyLibraryCover();
    }

    @Test
    void missingBooksCanBeRemovedAndCoverUpdatesKeepExistingButtons() {
        showMissingBook();
        removeMissingBook();
        replaceCoverAndOpenSameButton();
        clearPanel();
    }

    @Test
    void groupTrashClearsEveryChapterOnTheCard() {
        showGroup();
        removeAllChapters();
    }
}
