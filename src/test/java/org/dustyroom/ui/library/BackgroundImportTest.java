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
