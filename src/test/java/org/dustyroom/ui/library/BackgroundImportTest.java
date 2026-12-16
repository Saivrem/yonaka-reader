package org.dustyroom.ui.library;

import org.dustyroom.be.i18n.I18n;
import org.dustyroom.be.models.library.ScanProgress;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.BackgroundImportFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.time.Duration;
import java.util.List;

import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

class BackgroundImportTest extends BackgroundImportFixture {
    @Test
    void refreshAfterRestartFindsANewChapterAndATitleInAPreviouslyEmptyFolder() throws IOException, InterruptedException {
        importFolder();
        importEmptyFolder();
        restartLibrary();
        addNestedArchive();
        addNewTitle();

        refresh();

        checkRefreshReport(2, 2);
        checkUpdatedFolders();
    }

    @Test
    void refreshDoesNotRestoreARemovedSeriesEvenWithANewChapter() throws IOException {
        importFolder();
        hideSeries();
        addNestedArchive();

        refresh();

        Edt.run(this::checkRemovedReport);
        checkEmptyShelf();
    }

    @Test
    void refreshWithoutImportedFoldersFinishesWithoutScanningNeighbours() {
        refresh();

        Edt.run(this::checkEmptyReport);
        checkEmptyShelf();
    }

    @Test
    void addingAFolderOfKnownChaptersEnablesRefreshForAnExistingLibrary() throws IOException {
        prepareUnregisteredSeries();
        importFolder();
        Edt.run(() -> checkCompletedReport(0, 2));
        addNestedArchive();

        refresh();

        Edt.run(() -> completedRefresh(1, 2, 1));
        checkExpandedSeries();
    }

    @Test
    void firstRefreshOfAnOldLibraryFindsSiblingTitlesAndNestedChapters() throws IOException, InterruptedException {
        prepareUnregisteredSeries();
        addNestedArchive();
        addSiblingTitle();

        refresh();
        Edt.run(() -> completedRefresh(2, 2, 1));
        checkRecoveredFolder();
        restartLibrary();

        refresh();
        Edt.run(() -> completedRefresh(0, 4, 1));
        checkRecoveredFolder();
    }

    @Test
    void aRegisteredFolderDisablesRecoveryOfOtherRoots() throws IOException {
        prepareUnregisteredSeries();
        importEmptyFolder();
        addNestedArchive();

        refresh();

        Edt.run(() -> completedRefresh(0, 0, 0));
        checkInitialSeries();
    }

    @Test
    void completedReportsDoNotBlockExit() {
        importFolder();

        assertTrue(Edt.call(() -> controller.confirmExit(controller.panel())));
    }

    @Test
    void anInvalidSelectionIsNotRememberedForRefresh() {
        Edt.run(() -> controller.importFolder(secondRoot));
        awaitReport();

        Edt.run(() -> assertEquals("import.failed", controller.currentReport().getOutcome()));
        checkNoFoldersRemembered();
    }

    @Test
    void refreshDuringAnImportKeepsTheRunningReport() {
        Edt.run(() -> {
            controller.importFolder(root);
            ImportReport running = controller.currentReport();
            clickRefresh();
            assertSame(running, controller.currentReport());
        });
        awaitReport();

        checkInitialReport();
    }

    @Test
    void competingRequestKeepsTheRunningImportAndItsReport() {
        Edt.run(this::requestAnotherFolderDuringImport);
        awaitReport();

        checkInitialReport();
        checkInitialSeries();
    }

    @Test
    void repeatingAnUnchangedFolderCountsKnownChaptersOnly() {
        importFolder();
        checkInitialReport();

        importFolder();

        Edt.run(() -> checkCompletedReport(0, 2));
        checkInitialSeries();
    }

    @Test
    void repeatingImportAddsOnlyTheNewNestedChapterToTheExistingSeries() throws IOException {
        importFolder();
        checkInitialReport();
        checkInitialSeries();
        addNestedArchive();

        importFolder();

        checkExpandedReport();
        checkExpandedSeries();
    }

    @Test
    void resumingAfterAStopKeepsTheFirstChapterAndAddsTheRest() {
        stopOnFirstWork(controller::stopImport);
        importFolder();
        Edt.run(this::checkStoppedReport);

        importFolder();

        Edt.run(() -> checkCompletedReport(1, 1));
        checkInitialSeries();
    }

    @Test
    void stoppingAfterEveryResultArrivedPreservesCompletion() {
        List<ScanProgress> scan = completedEmptyScan();
        Edt.run(() -> {
            ImportReport report = new ImportReport(root);
            report.update(scan);

            report.finish(true, null);

            assertEquals("import.complete", report.getOutcome());
            assertEquals(100, report.getPercent());
        });
    }

    @Test
    void stoppingOnTheFirstShelfUpdateKeepsThatChapterReadable() {
        stopOnFirstWork(controller::stopImport);

        importFolder();

        Edt.run(this::checkStoppedReport);
        checkFirstChapterOpens();
    }

    private void requestAnotherFolderDuringImport() {
        controller.importFolder(root);
        ImportReport running = controller.currentReport();
        assertNull(running.getOutcome());
        controller.importFolder(root);
        assertSame(running, controller.currentReport());
        controller.importFolder(series);
        assertSame(running, controller.currentReport());
    }

    private void importFolder() {
        Edt.run(() -> controller.importFolder(root));
        awaitReport();
    }

    private void importEmptyFolder() throws IOException {
        prepareSecondFolder();
        Edt.run(() -> controller.importFolder(secondRoot));
        awaitReport();
    }

    private void refresh() {
        Edt.run(this::clickRefresh);
        awaitReport();
    }

    private void checkRefreshReport(int added, int known) {
        Edt.run(() -> {
            ImportReport report = completedRefresh(added, known, 1);
            assertEquals(5, report.getProgress().getTotalFolders());
            assertEquals(1, report.getRowCount());
            assertEquals(root.resolve(emptyArchive()).toString(), report.getValueAt(0, 0));
            assertEquals(I18n.text("scan.noPages"), report.getValueAt(0, 1));
        });
    }

    private void checkEmptyReport() {
        ImportReport report = completedRefresh(0, 0, 0);
        assertEquals(0, report.getProgress().getTotalFolders());
        assertEquals(0, report.getRowCount());
    }

    private void checkRemovedReport() {
        ImportReport report = completedRefresh(0, 0, 4);
        assertEquals(4, report.getRowCount());
    }

    private ImportReport completedRefresh(int added, int known, int skipped) {
        ImportReport report = controller.currentReport();
        assertTrue(report.isRefresh());
        assertEquals("import.complete", report.getOutcome());
        assertNull(report.getError());
        assertEquals(100, report.getPercent());
        assertEquals(added, report.getAdded());
        assertEquals(known, report.getKnown());
        assertEquals(skipped, report.getSkipped());
        assertEquals(added + known + skipped, report.getProgress().getTotalFiles());
        assertEquals(report.getProgress().getTotalFolders(), report.getProgress().getFolders());
        return report;
    }

    private void awaitReport() {
        await("background import")
                .atMost(Duration.ofSeconds(10))
                .until(() -> Edt.call(() -> controller.currentReport().getOutcome() != null));
    }

    private void checkInitialReport() {
        Edt.run(() -> checkCompletedReport(2, 0));
    }

    private void checkExpandedReport() {
        Edt.run(() -> checkCompletedReport(1, 2));
    }

    private void checkCompletedReport(int added, int known) {
        ImportReport report = controller.currentReport();
        assertNull(report.getError());
        assertEquals(root, report.getDirectory());
        assertEquals("import.complete", report.getOutcome());
        assertEquals(100, report.getPercent());
        assertEquals(added, report.getAdded());
        assertEquals(known, report.getKnown());
        assertEquals(1, report.getSkipped());
        assertEquals(1, report.getRowCount());
        assertEquals(emptyArchive(), report.getValueAt(0, 0));
        assertEquals(I18n.text("scan.noPages"), report.getValueAt(0, 1));
    }

    private void checkStoppedReport() {
        ImportReport report = controller.currentReport();
        assertNull(report.getError());
        assertEquals("import.stopped", report.getOutcome());
        assertTrue(report.getPercent() < 100);
        assertEquals(1, report.getAdded());
        assertEquals(0, report.getKnown());
        assertEquals(0, report.getSkipped());
        assertEquals(0, report.getRowCount());
    }
}
