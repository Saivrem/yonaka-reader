package org.dustyroom.ui.components;

import org.dustyroom.ui.support.library.RecentFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class RecentBooksPanelTest extends RecentFixture {
    @ParameterizedTest(name = "Group by folder in {0}")
    @CsvFileSource(resources = "/ui/recent-grouping.csv")
    void changingLanguageUpdatesTheGroupingLabelAndKeepsTheSelection(String language, String label) {
        disableGrouping();

        changeLanguage(language);

        expectGroupingOff(label);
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
