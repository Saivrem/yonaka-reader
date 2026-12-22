package org.dustyroom.ui.loading;

import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.ui.support.session.SeriesNavigationFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.dustyroom.be.models.state.VolumeBoundary.NEXT_VOLUME;
import static org.dustyroom.be.models.state.VolumeBoundary.WRAP;

class SeriesNavigationTest extends SeriesNavigationFixture {
    @ParameterizedTest(name = "Chapter order via {0}")
    @ValueSource(strings = {"file", "folder", "shelf"})
    void navigatesWholeAndFractionalChaptersInBothDirections(String opening) throws IOException {
        openNumberedSeries(opening);

        expectBookBoundary(reader::previousVolume, "bookStart");
        followChapterOrder(Direction.NEXT);
        expectBookBoundary(reader::nextVolume, "bookLimits");
        followChapterOrder(Direction.PREV);
    }

    @ParameterizedTest(name = "{0} via {1}")
    @CsvFileSource(resources = "/session/volume-folders.csv")
    void visitsVolumeFoldersInOrderAcrossManualAndAutomaticTurns(String example, String opening, String format,
                                                                 String first, String second) throws IOException {
        openVolumeFolders(opening, format, first, second);

        checkManualAndAutomaticSwitches();
    }

    @ParameterizedTest(name = "First opening via {0}")
    @ValueSource(strings = {"file", "folder", "shelf"})
    void recentShowsTheOpeningPreviewEvenWhenItsPngDisappearsBeforeRefresh(String opening) throws IOException {
        openForPreview(opening);

        saveAndRemovePreviewBeforeRefresh();

        expectGeneratedPreview();
    }

    @Test
    void aReplacementBeforeRefreshSupersedesTheGeneratedPreview() throws IOException {
        openForPreview("file");
        saveAndRemovePreviewBeforeRefresh();

        replaceDirectPreview();

        expectReplacementPreview();
    }

    @Test
    void aConfirmedRemovalSurvivesImmediateExit() throws IOException {
        importSeries();
        requestRemoval();

        closeReader();

        expectEmptyShelf();
    }

    @Test
    void opensBookmarkByPageIdWithSavedPresentationInsteadOfLatestHistory() {
        bookmarkWithDifferentPresentation("first");

        openCapturedBookmark();

        expectBookmarkedSpread("first");
    }

    @ParameterizedTest(name = "Missing page opened through {0}")
    @ValueSource(strings = {"recent", "chapter", "bookmark"})
    void aMissingShelfPageCannotBeReplacedByItsNeighborBeforeRefresh(String entry) throws IOException {
        removeSavedPageBeforeRefresh();

        reopenShelfPage(entry);

        expectMissingPagePreserved();
    }

    @Test
    void aDirectBookmarkOnTheSamePageCannotDetachAShelfBookmark() throws IOException {
        importSeries();
        bookmarkLastPage("first");
        replaceBookWithMatchingDirectBookmark();

        openCapturedBookmark();

        expectUnavailableSelection("missingVolume");
    }

    @Test
    void aDeletedBookmarkCannotBeOpenedFromAStaleMenu() {
        bookmarkWithDifferentPresentation("first");
        deleteCapturedBookmark();

        openCapturedBookmark();

        expectUnavailableSelection("missingSelection");
    }

    @Test
    void aRemovedShelfBookmarkStaysUnavailableAfterReimport() throws IOException {
        importSeries();
        bookmarkLastPage("first");
        requestRemoval();
        expectShelfBookmarkRemoved();
        importSeries();

        openCapturedBookmark();

        expectUnavailableSelection("missingSelection");
    }

    @Test
    void zipAndCbzSkipAnImportedPdfUnderAMacOsMetadataPrefix() throws IOException {
        openSeriesWithPdf();

        checkManualAndAutomaticSwitches();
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

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/stale-recent.csv")
    void staleRecentEntryCannotOpenAReplacement(String name, boolean grouped, boolean saved) {
        replaceRecentVolume(grouped, saved);

        openCapturedRecent();

        expectUnavailableSelection("missingVolume");
    }

    @ParameterizedTest(name = "Replacement opened through {0}")
    @ValueSource(strings = {"image", "folder"})
    void replacingAnAlbumRetiresBothDirectPositions(String opening) throws IOException {
        rememberAlbumBothWays();

        replaceAlbum(opening);
        rememberPosition();
        expectOnlyReplacement();
        removeCurrentVolume();

        expectNoEarlierVolumes();
    }

    @Test
    void removingAnOldCardCannotDeleteTheReplacement() {
        replaceRecentVolume(false, true);

        removeCapturedRecent();

        expectReplacementStillSaved();
    }

    @Test
    void aLateSaveCannotOverwriteAnotherReadersReplacement() {
        replaceInSecondReader();

        saveOldPage();

        expectReplacementStillSaved();
    }

    @Test
    void aBookmarkDialogCannotAttachTheDisplayedPageToAReplacement() {
        openSeriesFolder();
        expectChapter("first");
        rememberPosition();

        tryBookmarkingReplacedFolder();
    }

    @Test
    void aBookmarkCannotResumeAnotherBookInTheSameFolder() {
        bookmarkFolderAndReplaceIt();

        openCapturedBookmark();

        expectUnavailableSelection("missingSelection");
    }

    @ParameterizedTest(name = "Continuing automatically = {0}")
    @ValueSource(booleans = {false, true})
    void changingVolumesCannotEnterTheReplacementBook(boolean automatic) {
        replaceActiveFolder();

        changeFromLastPage(automatic);

        expectUnavailableSelection("missingVolume");
    }

    @Test
    void recentSelectionWithoutALibraryEntryUsesItsFolder() {
        openDirectly("first");
        rememberPosition();
        reader.unload();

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

    @ParameterizedTest(name = "Artwork above image volumes: {0} and {1}")
    @CsvFileSource(resources = "/books/series-artwork.csv")
    void openingAndNavigatingSkipArtworkAboveImageVolumes(String image, String variant, String keyword) throws IOException {
        openImageSeriesWithArtwork(image, variant, keyword);

        expectBookBoundary(reader::previousVolume, "bookStart");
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
    void replacingALostFolderMarkerKeepsTheEarlierVolumeReadableAtItsSavedPage() {
        loseMarkerAfterReadingTwoVolumes();
        openSeriesFolder();
        expectLastPage("fourth");
        rememberPosition();
        expectFolderMarker();

        reader.previousVolume();

        expectLastPage("first");
    }

    @Test
    void savingANewFirstVolumeRetiresEveryDirectVolumeOfTheReplacedFolder() throws IOException {
        replaceSeriesAfterReadingTwoVolumes();
        openReplacementWithNewFirstVolume();

        rememberPosition();
        expectOnlyReplacement();
        removeCurrentVolume();

        expectNoEarlierVolumes();
    }

    @Test
    void turningAfterAFailedFirstSaveRetriesTheWholeReplacement() throws IOException, SQLException {
        replaceSeriesAfterReadingTwoVolumes();
        openSeriesFolder();
        expectChapter("first");
        rejectFirstFrame();

        reader.next();
        expectLastPage("first");
        rememberPosition();

        expectOnlyReplacement();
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

    @ParameterizedTest(name = "Reopen {0}")
    @CsvFileSource(resources = "/session/restore-spread.csv")
    void reversingAfterReopeningRestoresEverySpread(String name, String pages, boolean shifted, String spreads)
            throws IOException {
        openSpreads(pages, shifted, spreads);
        readToLastSpread();
        reopenCurrentSpread();

        returnToFirstSpread();
    }

    @ParameterizedTest(name = "Wrap {0}")
    @CsvFileSource(resources = "/session/restore-spread.csv")
    void wrappingBackRestoresEverySpreadBeforeAndAfterAForwardPass(String name, String pages, boolean shifted,
                                                                  String spreads) throws IOException {
        openSpreads(pages, shifted, spreads);
        setBoundary(WRAP);

        wrapBackToLastSpread();
        returnToFirstSpread();

        readToLastSpread();
        wrapForwardToFirstSpread();
        wrapBackToLastSpread();
        returnToFirstSpread();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/damaged-spread.csv")
    void anEarlierUnreadablePageDoesNotBlockThePreviousSpread(String name, String layout, String expected)
            throws IOException {
        openLastImage(layout);

        reader.previous();

        expectFolderSpread(expected);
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

        checkManualAndAutomaticSwitches();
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
    void anOpenFlatBookPicksUpItsFirstVolumeAfterConfirmedReimport() throws IOException {
        openFlatBook();

        confirmSeriesExpansion();
        reader.nextVolume();

        expectChapter("first");
    }

    @Test
    void volumeNavigationSkipsImageFoldersThatHaveLostTheirPages() throws IOException {
        openImageSeriesWithEmptyMiddleVolume();

        checkManualAndAutomaticSwitches();
    }

    @Test
    void confirmedReimportExtendsTheSeriesDuringReading() throws IOException {
        disconnectChapter("fifth");
        importSeries();
        selectChapter("fourth");
        reconnectChapter("fifth");
        confirmSeriesExpansion();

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

        checkManualAndAutomaticSwitches();
    }
}
