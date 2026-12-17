package org.dustyroom.ui.loading;

import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.ui.support.session.SeriesNavigationFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;

import static org.dustyroom.be.models.state.VolumeBoundary.NEXT_VOLUME;
import static org.dustyroom.be.models.state.VolumeBoundary.WRAP;

class SeriesNavigationTest extends SeriesNavigationFixture {
    @Test
    void aConfirmedRemovalSurvivesImmediateExit() throws IOException {
        importSeries();
        requestRemoval();

        closeReader();

        expectEmptyShelf();
    }

    @Test
    void aBookmarkCapturedBeforeRemovalOpensDirectlyAfterReimport() throws IOException {
        importSeries();
        bookmarkLastPage("first");
        requestRemoval();
        expectDetachedBookmark();
        importSeries();

        openCapturedBookmark();

        expectDirectLastPage("first");
    }

    @Test
    void zipAndCbzSkipAnImportedPdfUnderAMacOsMetadataPrefix() throws IOException {
        openSeriesWithPdf();

        checkManualSwitches();
        checkAutomaticSwitches();
    }

    @Test
    void manualSwitchesStopAtBothEndsOfTheSeriesWithoutReloading() throws IOException {
        importSeries();
        selectChapter("first");
        reader.last();
        expectLastPage("first");
        expectBookBoundary(reader::previousVolume, "bookStart");

        selectChapter("last");
        expectBookBoundary(reader::nextVolume, "bookLimits");
    }

    @Test
    void manualSwitchesWrapInLibraryOrderWhenEnabled() throws IOException {
        importSeries();
        selectChapter("first");
        enableVolumeWrapping();

        reader.previousVolume();
        expectChapter("last");
        reader.nextVolume();
        expectChapter("first");
    }

    @Test
    void stopAndWrapRemainLocalToTheOpenChapter() throws IOException {
        importSeries();
        selectChapter("fourth");

        turnPastEnd();
        expectLastPage("fourth");
        setBoundary(WRAP);
        reader.next();
        expectChapter("fourth");
    }

    @Test
    void openingTheSameFileDirectlyDropsTheLibraryOrder() throws IOException {
        importSeries();
        selectChapter("fourth");

        openDirectly("fourth");
        expectBookBoundary(reader::nextVolume, "bookEnd");

        reader.previousVolume();
        expectChapter("first");
    }

    @Test
    void recentSelectionWithoutALibraryEntryUsesItsFolder() {
        openRecentArchive("first");
        expectChapter("first");

        reader.nextVolume();

        expectChapter("fourth");
    }

    @Test
    void coverBesideChildVolumesDoesNotBecomeAnExtraImageVolume() throws IOException {
        addSeriesCover();

        openSeriesFolder();

        expectChapter("first");
        reader.nextVolume();
        expectChapter("fourth");
    }

    @Test
    void reopeningTheSelectedDirectoryResumesItsVolumeIndependentlyOfTheShelf() throws IOException {
        importSeries();
        openSeriesFolder();
        expectChapter("first");
        reader.nextVolume();
        reader.last();
        expectLastPage("fourth");
        rememberPosition();
        selectChapter("first");
        rememberPosition();

        openSeriesFolder();

        expectLastPage("fourth");
    }

    @Test
    void anotherSeriesAtTheSamePathStartsOnTheFirstPageOfEachVolume() {
        replaceSeriesAfterReadingTwoVolumes();

        openSeriesFolder();

        expectChapter("first");
        reader.nextVolume();
        expectChapter("fourth");
    }

    @Test
    void reopeningAFolderSkipsTheSavedImageVolumeWhenItHasLostItsPages() throws IOException {
        emptySavedImageVolume();

        openSeriesFolder();

        expectRemainingImageVolume();
        expectBookBoundary(reader::nextVolume, "bookEnd");
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void anExplicitArchiveLinkUsesItsOwnFolderAndSkipsOtherLinks() throws IOException {
        openLinkedArchive();

        reader.nextVolume();

        expectSiblingOfLink();
        expectBookBoundary(reader::nextVolume, "bookEnd");
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/restore-spread.csv")
    void previousRestoresTheLastSpreadBeforeReopening(String name, String pages, boolean shifted, String spreads)
            throws IOException {
        readSpreads(pages, shifted, spreads);
        reopenCurrentSpread();

        reader.previous();

        expectPreviousSpread();
    }

    @Test
    void revisitingTheSameArchiveThroughRecentRetainsItsDirectPositionAndLimits() throws IOException {
        importSeries();
        openDirectly("fourth");
        reader.last();
        expectLastPage("fourth");
        rememberPosition();

        selectChapter("fourth");
        rememberPosition();

        openRecentArchive("fourth");
        expectLastPage("fourth");
        expectBookBoundary(reader::nextVolume, "bookEnd");
    }

    @Test
    void flatLibraryBooksSkipArchivesThatWereNeverImported() throws IOException {
        openFlatBookWithUnlistedArchive();

        checkManualSwitches();
        checkAutomaticSwitches();
    }

    @Test
    void aSingleImportedChapterDoesNotLeadToAnUnrelatedArchiveBesideIt() {
        registerOnly("first");
        selectChapter("first");
        enableVolumeWrapping();
        expectBookBoundary(reader::previousVolume, "bookStart");

        setBoundary(NEXT_VOLUME);
        reader.last();
        expectLastPage("first");
        expectBookBoundary(reader::next, "bookLimits");
    }

    @Test
    void aChapterThatWentOfflineIsSkippedUntilItReturns() throws IOException {
        importSeries();
        selectChapter("fourth");
        disconnectChapter("fifth");

        reader.nextVolume();
        expectChapter("last");
        reconnectChapter("fifth");
        reader.previousVolume();
        expectChapter("fifth");
    }

    @Test
    void aFlatBookAlreadyOpenOnTheShelfPicksUpItsFirstVolumeDuringImport() throws IOException {
        openFlatBook();

        importSeries();
        reader.nextVolume();

        expectChapter("first");
    }

    @Test
    void volumeNavigationSkipsImageFoldersThatHaveLostTheirPages() throws IOException {
        openImageSeriesWithEmptyMiddleVolume();

        checkManualSwitches();
        checkAutomaticSwitches();
    }

    @Test
    void aRefreshDuringReadingCanExtendTheCurrentSeries() throws IOException {
        disconnectChapter("fifth");
        importSeries();
        selectChapter("fourth");
        reconnectChapter("fifth");
        importSeries();

        reader.nextVolume();

        expectChapter("fifth");
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/restore-volume.csv")
    void switchingChaptersRestoresTheSavedPageAndReadingMode(String name, String start, Direction direction,
                                                            boolean automatic) throws IOException {
        openBesideSavedChapter(start);

        switchChapter(direction, automatic);

        expectSavedPosition();
    }

    @ParameterizedTest
    @MethodSource("mixedFormats")
    void mixedSeriesOnlyNavigateWithinTheSelectedFormat(String format) throws IOException {
        openMixedSeries(format);

        checkManualSwitches();
        checkAutomaticSwitches();
    }
}
