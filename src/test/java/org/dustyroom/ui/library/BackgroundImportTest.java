package org.dustyroom.ui.library;

import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.BackgroundImportFixture;
import org.dustyroom.ui.support.library.BackgroundImportReport;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackgroundImportTest extends BackgroundImportFixture {
    @Test
    void fractionalChaptersKeepTheirOrderAndPositionAcrossRefreshAndRestart() throws IOException, InterruptedException {
        addFractionalChapters();
        importFolder();
        saveFractionalChapterPosition();
        checkChapterOrderAndPosition();

        refresh();
        checkReport("fractionalChapters");
        checkChapterOrderAndPosition();

        restartLibrary();
        checkChapterOrderAndPosition();
    }

    @Test
    void importKeepsDirectFileHistorySeparateOnHome() throws IOException {
        prepareReadVolumes();
        showHomeWithSeparateVolumes();

        importVolumes();

        checkSeparateDirectReads();
    }

    @Test
    void reimportingARemovedSeriesDoesNotChangeTheOriginOfEarlierReads() throws IOException {
        prepareReadVolumes();
        importVolumes();
        removeNovel();
        showHomeWithSeparateVolumes();

        refresh();

        checkSeparateDirectReads();
    }

    @Test
    void stoppingImportLeavesDirectHistoryIntact() throws IOException {
        prepareReadVolumes();
        showHomeWithSeparateVolumes();
        stopOnFirstWork(controller::stopImport);

        importVolumes();

        checkSeparateDirectReads();
    }

    @Test
    void refreshReportsEveryFileInAMixedFolderAndKeepsItsEarlierChapters() throws IOException {
        importFolder();
        addLooseImage();

        refresh();

        checkReport("mixed");
        checkInitialSeries();
    }

    @ParameterizedTest(name = "Artwork beside archives: {0} and {1}")
    @CsvFileSource(resources = "/books/series-artwork.csv")
    void importRefreshAndReimportExcludeRecognizedArtwork(String image, String variant, String keyword) throws IOException {
        addSeriesArtwork(image, variant, keyword);
        importFolder();
        checkReport("initial");
        checkInitialSeries();

        checkNewChapterAfterRefresh();
    }

    @Test
    void emptyRefreshShowsProgressOnlyOnManualRequest() {
        runAndAwait(this::startQuietly);
        assertFalse(progressVisible());
        checkReport("noFolders");
        checkEmptyShelf();

        refresh();

        assertTrue(progressVisible());
        checkReport("noFolders");
        checkEmptyShelf();
    }

    @Test
    void startupRefreshFlagsAnAddedChapterAndImportsANewTitleOnlyOnce()
            throws IOException, InterruptedException, SQLException {
        importFolder();
        importEmptyFolder();
        restartLibrary();
        addNestedArchive();
        addNewTitle();

        runAndAwait(this::startAndRequestRefresh);

        checkReport("twoFolders");
        checkUpdatedFolders();
        Edt.run(this::repeatStartup);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/background-moves.csv")
    void refreshRelocatesAMarkedSeriesOnlyWhenItsOldParentIsAvailable(
            String name, String parent, boolean connected, String report) throws IOException {
        importFolder();
        personalizeSeries();
        moveSeries(parent, connected);

        refresh();

        checkReport(report);
        checkRetainedSeries();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/background-move-conflict.csv")
    void aKnownMarkerTakesPriorityOverThePreviousOccupant(String name, boolean additional) throws IOException {
        moveOverExistingChapter(additional);

        refresh();
        checkRetainedSeries();
        refresh();
        checkRetainedSeries();

        reimportDisplacedParent();
        refresh();
        checkRetainedSeries();
    }

    @Test
    void refreshingAMissingShelfMarkerPreservesDirectReadsOfTheSameBook() {
        importFolder();
        readFolderAndLoseMarker();

        refresh();

        checkRenewedMarker();
    }

    @Test
    void refreshFlagsTheWholeSeriesWhenAChapterWasRenamed() throws IOException {
        importFolder();
        personalizeSeries();
        renameChapter();

        refresh();

        checkReport("changedSeries");
        checkRetainedSeries();
    }

    @Test
    void movingAnExpandedSeriesRequiresConfirmationBeforeRebindingIt() throws IOException {
        importFolder();
        personalizeSeries();
        moveExpandedSeries();

        refresh();
        checkRetainedSeries();
        refresh();
        checkRetainedSeries();
    }

    @ParameterizedTest(name = "{0}")
    @ValueSource(strings = {"timestamps only", "repacked"})
    void refreshCachesUnchangedDocuments(String change) throws IOException, SQLException {
        importDocuments();
        updateUnchangedDocuments(change);

        refresh();

        checkReport("cachedDocuments");
        checkRenewedStamps();
        checkCachedRefresh();
    }

    @ParameterizedTest(name = "{0} page")
    @ValueSource(strings = {"renamed", "repainted"})
    void refreshDetectsAChangedPageInAnArchiveOfTheSameSize(String change) throws IOException {
        importDocuments();
        changeArchiveKeepingItsSize(change);

        refresh();

        checkChangedArchive();
    }

    @Test
    void refreshRejectsInvalidReplacementsWithThePreviousSizeAndTimestamp() throws IOException {
        importDocuments();
        damageDocumentsWithoutChangingAttributes();
        replaceDocumentMarkers();

        refresh();

        checkReport("changedDocuments");
        checkUnchangedDocuments();
    }

    @Test
    void refreshReusesArchiveAndPdfValidationOnlyWhileTheirFileAttributesMatch() throws IOException, SQLException {
        importDocuments();
        checkCachedRefresh();

        damageDocumentsWithoutChangingAttributes();
        checkCachedRefresh();

        changeDocumentAttributes();
        refresh();

        checkReport("changedDocuments");
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/background-reimport.csv")
    void aDeletedBookIsImportedAsUnreadWithItsDefaultMetadata(String action, boolean refresh, String report)
            throws InterruptedException {
        importFolder();
        personalizeSeries();
        removeSeries();
        restartLibrary();

        scanAgain(refresh);

        checkReport(report);
        checkReimportedBooks();
    }

    @Test
    void refreshImportsEveryChapterOfADeletedSeriesIncludingNewFiles() throws IOException {
        importFolder();
        removeSeries();
        addNestedArchive();

        refresh();

        checkReport("reimportExpanded");
        checkExpandedSeries();
    }

    @Test
    void removingDuringRefreshExcludesTheSeriesOnlyFromThatScan() throws IOException {
        importFolder();
        addNestedArchive();

        removeDuringRefresh(controller::removeConfirmed);
        checkReport("removed");
        checkEmptyShelf();

        refresh();

        checkReport("reimportExpanded");
        checkExpandedSeries();
    }

    @Test
    void removingASeriesBeforeTheOwnershipLookupExcludesItsChaptersAsStandaloneBooks() throws InterruptedException {
        importFolder();

        removeDuringChapterImport(controller::removeConfirmed);

        checkReport("removedChapters");
        checkEmptyShelf();
    }

    @Test
    void removingTheOnlyUnregisteredBookLeavesNoImplicitRefreshRoot() throws SQLException {
        prepareUnregisteredSeries();
        removeSeries();
        checkNoFoldersRemembered();

        refresh();

        checkReport("noFolders");
        checkNoFoldersRemembered();
        checkEmptyShelf();
    }

    @Test
    void aRemovedBookReturnsOnlyOnceItsFolderIsAccessible() throws IOException {
        importFolder();
        removeSeries();
        disconnectFolder();
        refresh();
        checkReport("offline");
        checkEmptyShelf();

        reconnectFolder();
        refresh();

        checkReport("reimport");
        checkReimportedBooks();
    }

    @Test
    void reimportingAnImageChapterPreservesTheSeparateVolumeAtTheSamePath() throws IOException {
        importOverlappingBooks();
        removeNovel();
        addBonusChapter();

        refresh();

        checkReport("activeVolume");
        confirmVolumeReimport();
        checkExpandedVolume();
    }

    @Test
    void reimportingASeriesPreservesTheStandaloneArchiveInItsFolder() throws IOException {
        importStandaloneAndSeries();
        removeNovel();

        refresh();

        checkReport("oneNewOneKnown");
        checkReimportedBooks();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/background-rebuild.csv")
    void confirmedReimportPreservesTheOwnerOfAnOverlappingChapter(String name, boolean nested) throws IOException {
        changeNovelWithOverlappingChapter(nested);
        refresh();

        confirmNovelReimport();

        checkOriginalOwners();
        refresh();
        checkOriginalOwners();
    }

    @Test
    void reimportWithOnlyAnotherBooksChaptersKeepsTheWarningAndBothBooks() throws IOException {
        removeLastOwnedChapter();
        refresh();

        assertThrowsExactly(IllegalStateException.class, this::confirmNovelReimport);

        checkOriginalOwners();
    }

    @Test
    void refreshImportsTheDeletedArchiveOnceRegardlessOfFolderCase() throws IOException, SQLException {
        importBothSpellings();
        removeOriginalArchive();

        refresh();

        checkCaseSensitiveRootsAndBooks();
    }

    @Test
    void refreshingAnOlderSpellingPreservesTheOwnerAndItsKnownChapter() throws IOException {
        prepareEarlierSpelling();

        refresh();

        checkReport("earlierSpelling");
        confirmEarlierSpellingReimport();
        checkEarlierSpelling();
    }

    @Test
    void stoppingAQueuedRefreshDoesNotRegisterParentsOfOldBooks() throws InterruptedException, SQLException {
        prepareUnregisteredSeries();

        stopQueuedRefresh(controller::stopImport);

        checkReport("stoppedBeforeScan");
        checkNoFoldersRemembered();
        checkInitialSeries();
    }

    @Test
    void addingAFolderOfKnownChaptersEnablesRefreshForAnExistingLibrary() throws IOException, SQLException {
        prepareUnregisteredSeries();
        importFolder();
        checkReport("known");
        checkOriginalFolder();

        checkNewChapterAfterRefresh();
    }

    @Test
    void firstRefreshOfAnOldLibraryFindsSiblingTitlesAndNestedChapters()
            throws IOException, InterruptedException, SQLException {
        prepareUnregisteredSeries();
        addNestedArchive();
        addSiblingTitle();

        refresh();
        checkReport("recovered");
        checkRecoveredFolder();
        restartLibrary();

        refresh();
        checkReport("repeated");
        checkRecoveredFolder();
    }

    @Test
    void aRegisteredFolderDisablesRecoveryOfOtherRoots() throws IOException {
        prepareUnregisteredSeries();
        importEmptyFolder();
        addNestedArchive();

        refresh();

        checkReport("onlyEmptyFolder");
        checkInitialSeries();
    }

    @Test
    void completedReportsDoNotBlockExit() {
        importFolder();

        assertTrue(progressVisible());
        assertTrue(Edt.call(() -> controller.confirmExit(controller.panel())));
    }

    @Test
    void anInvalidSelectionIsNotRememberedForRefresh() throws SQLException {
        importMissingFolder();

        checkReport("missing");
        checkNoFoldersRemembered();
    }

    @Test
    void competingRequestsKeepTheRunningImportAndItsReport() {
        runAndAwait(this::repeatRequestsDuringImport);

        checkReport("initial");
        checkInitialSeries();
    }

    @Test
    void repeatedImportsKeepExistingChaptersUntilAnAdditionIsConfirmed() throws IOException {
        importFolder();
        checkReport("initial");
        checkInitialSeries();

        importFolder();
        checkReport("known");
        checkInitialSeries();

        addNestedArchive();
        importFolder();
        checkReport("expanded");
        checkPendingSeries();
    }

    @Test
    void stoppedImportLeavesTheFirstChapterReadableAndRequiresConfirmationForTheRest() {
        stopOnFirstWork(controller::stopImport);
        importFolder();
        checkReport("stoppedAfterFirst");
        checkFirstChapterOpens();

        importFolder();

        checkReport("resumed");
        checkPendingFirstChapter();
    }

    @Test
    void stoppingAfterEveryResultArrivedPreservesCompletion() {
        List<ScanProgress> scan = completedEmptyScan();
        Edt.run(() -> {
            ImportReport report = new ImportReport(root);
            report.update(scan);

            report.finish(true, null);

            checkReport("completedBeforeStop", snapshot(report));
        });
    }

    private boolean progressVisible() {
        return Edt.call(() -> controller.importButton().isVisible());
    }

    private void startQuietly() {
        controller.refreshOnStartup();
        assertFalse(progressVisible());
    }

    private void startAndRequestRefresh() {
        startQuietly();
        requestRefreshWhileBusy();
    }

    private void requestRefreshWhileBusy() {
        ImportReport running = controller.currentReport();
        assertNull(running.getOutcome());
        clickRefresh();
        assertTrue(progressVisible());
        assertSame(running, controller.currentReport());
    }

    private void repeatStartup() {
        ImportReport completed = controller.currentReport();
        controller.refreshOnStartup();
        assertSame(completed, controller.currentReport());
    }

    private void repeatRequestsDuringImport() {
        controller.importFolder(root);
        requestRefreshWhileBusy();
        ImportReport running = controller.currentReport();
        controller.importFolder(root);
        assertSame(running, controller.currentReport());
        controller.importFolder(series);
        assertSame(running, controller.currentReport());
    }

    @Override
    protected boolean finished() {
        return controller.currentReport().getOutcome() != null;
    }

    @Override
    protected BackgroundImportReport currentReport() {
        return snapshot(controller.currentReport());
    }

    private BackgroundImportReport snapshot(ImportReport report) {
        ScanProgress progress = report.getProgress();
        return new BackgroundImportReport(relativePath(report.getDirectory()), report.getOutcome(), report.getError(),
                report.getPercent(), report.getAdded(), report.getKnown(), report.getSkipped(), report.getProcessed(),
                progress == null ? null : progress.getFolders(), progress == null ? null : progress.getTotalFolders(),
                progress == null ? null : progress.getTotalFiles(), rejections(report));
    }
}
