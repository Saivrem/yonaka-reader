package org.dustyroom.ui.library;

import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.BackgroundImportFixture;
import org.dustyroom.ui.support.library.BackgroundImportReport;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.SQLException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackgroundImportTest extends BackgroundImportFixture {
    @Test
    void importGroupsReadVolumesOnTheOpenHomeScreen() throws IOException {
        prepareReadVolumes();
        showHomeWithSeparateVolumes();

        importVolumes();

        checkRecentCards("merged");
    }

    @Test
    void refreshRestoresTheRecentGroupWhenEveryChapterIsKnown() throws IOException {
        prepareReadVolumes();
        importVolumes();
        hideNovel();
        showHomeWithSeparateVolumes();

        refresh();

        checkRecentCards("merged");
    }

    @Test
    void stoppingImportUpdatesRecentOnlyForTheCommittedVolume() throws IOException {
        prepareReadVolumes();
        showHomeWithSeparateVolumes();
        stopOnFirstWork(controller::stopImport);

        importVolumes();

        checkRecentCards("partial");
    }

    @Test
    void refreshReportsEveryFileInAMixedFolderAndKeepsItsEarlierChapters() throws IOException {
        importFolder();
        addDifferentArchiveFormat();

        refresh();

        checkReport("mixed");
        checkInitialSeries();
    }

    @Test
    void refreshAfterRestartFindsANewChapterAndATitleInAPreviouslyEmptyFolder()
            throws IOException, InterruptedException, SQLException {
        importFolder();
        importEmptyFolder();
        restartLibrary();
        addNestedArchive();
        addNewTitle();

        refresh();

        checkReport("twoFolders");
        checkUpdatedFolders();
    }

    @Test
    void refreshRestoresARemovedBookWithItsTitleProgressAndCompletionMarks() throws InterruptedException {
        importFolder();
        personalizeSeries();
        hideSeries();
        restartLibrary();

        refresh();

        checkReport("restored");
        checkRestoredBooks();
    }

    @Test
    void refreshRestoresARemovedSeriesAndAddsOnlyItsNewChapter() throws IOException {
        importFolder();
        hideSeries();
        addNestedArchive();

        refresh();

        checkReport("newChapter");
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

        checkReport("newChapter");
        checkExpandedSeries();
    }

    @Test
    void firstRefreshRecoversTheFolderEvenWhenTheLastBookWasRemoved() throws SQLException {
        prepareUnregisteredSeries();
        hideSeries();
        checkNoFoldersRemembered();

        refresh();

        checkReport("restored");
        checkOriginalFolder();
        checkRestoredBooks();
    }

    @Test
    void aRemovedBookReturnsOnlyOnceItsFolderIsAccessible() throws IOException {
        importFolder();
        hideSeries();
        disconnectFolder();
        refresh();
        checkReport("offline");
        checkEmptyShelf();

        reconnectFolder();
        refresh();

        checkReport("restored");
        checkRestoredBooks();
    }

    @Test
    void restoringAnImageChapterPreservesTheSeparateVolumeAtTheSamePath() throws IOException {
        importOverlappingBooks();
        hideNovel();
        addBonusChapter();

        refresh();

        checkReport("activeVolume");
        checkExpandedVolume();
    }

    @Test
    void restoringASeriesPreservesTheStandaloneArchiveInItsFolder() throws IOException {
        importStandaloneAndSeries();
        hideNovel();

        refresh();

        checkReport("activeStandalone");
        checkRestoredBooks();
    }

    @Test
    void refreshRestoresTheOriginalArchiveOnceRegardlessOfFolderCase() throws IOException, SQLException {
        importBothSpellings();
        hideOriginalArchive();

        refresh();

        checkCaseSensitiveRootsAndBooks();
    }

    @Test
    void refreshingAnOlderSpellingPreservesTheOwnerAndItsKnownChapter() throws IOException {
        prepareEarlierSpelling();

        refresh();

        checkReport("earlierSpelling");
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
    void refreshWithoutImportedFoldersFinishesWithoutScanningNeighbours() {
        refresh();

        checkReport("noFolders");
        checkEmptyShelf();
    }

    @Test
    void addingAFolderOfKnownChaptersEnablesRefreshForAnExistingLibrary() throws IOException, SQLException {
        prepareUnregisteredSeries();
        importFolder();
        checkReport("known");
        checkOriginalFolder();
        addNestedArchive();

        refresh();

        checkReport("newChapter");
        checkExpandedSeries();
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

        assertTrue(Edt.call(() -> controller.confirmExit(controller.panel())));
    }

    @Test
    void anInvalidSelectionIsNotRememberedForRefresh() throws SQLException {
        importMissingFolder();

        checkReport("missing");
        checkNoFoldersRemembered();
    }

    @Test
    void refreshDuringAnImportKeepsTheRunningReport() {
        whileImporting(this::clickRefresh);

        checkReport("initial");
    }

    @Test
    void competingRequestKeepsTheRunningImportAndItsReport() {
        whileImporting(this::repeatFolderSelection);

        checkReport("initial");
        checkInitialSeries();
    }

    @Test
    void repeatingAnUnchangedFolderCountsKnownChaptersOnly() {
        importFolder();
        checkReport("initial");

        importFolder();

        checkReport("known");
        checkInitialSeries();
    }

    @Test
    void repeatingImportAddsOnlyTheNewNestedChapterToTheExistingSeries() throws IOException {
        importFolder();
        checkReport("initial");
        checkInitialSeries();
        addNestedArchive();

        importFolder();

        checkReport("expanded");
        checkExpandedSeries();
    }

    @Test
    void resumingAfterAStopKeepsTheFirstChapterAndAddsTheRest() {
        stopOnFirstWork(controller::stopImport);
        importFolder();
        checkReport("stoppedAfterFirst");

        importFolder();

        checkReport("resumed");
        checkInitialSeries();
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

    @Test
    void stoppingOnTheFirstShelfUpdateKeepsThatChapterReadable() {
        stopOnFirstWork(controller::stopImport);

        importFolder();

        checkReport("stoppedAfterFirst");
        checkFirstChapterOpens();
    }

    private void whileImporting(Runnable request) {
        runAndAwait(() -> {
            controller.importFolder(root);
            ImportReport running = controller.currentReport();
            assertNull(running.getOutcome());
            request.run();
            assertSame(running, controller.currentReport());
        });
    }

    private void repeatFolderSelection() {
        ImportReport running = controller.currentReport();
        controller.importFolder(root);
        assertSame(running, controller.currentReport());
        controller.importFolder(series);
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
