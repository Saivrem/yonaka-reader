package org.dustyroom.be.library;

import org.dustyroom.be.models.library.LibraryImport;
import org.dustyroom.support.storage.ScanFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryScannerTest extends ScanFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/library/scan-trees.csv")
    void reportsProgressAndGroupsAllSourcesInNaturalOrder(String name, String input, String expected) throws IOException {
        expectTree(input, expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/library/scan-archive-stamps.csv")
    void retainsTheStoredFingerprintForNaturallyOrderedPages(String archive, String digest) throws IOException {
        expectArchiveStamp(archive, digest);
    }

    @Test
    void cancellationDuringArchiveVerificationStopsBeforePublishingTheChapter() {
        assertThrows(CancellationException.class, this::cancelDuringArchiveScan);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("rescanWorks")
    void reimportVerifiesOnlyTheSelectedWork(LibraryImport expected) throws IOException {
        expectRescan(expected);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/library/scan-rejected-works.csv")
    void reimportRejectsAnIncompleteReplacement(String name, String path) throws IOException {
        prepareRescan(path);

        assertThrows(IOException.class, this::rescan);
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("refreshCases")
    void refreshesEachPathOnceWithSharedTotals(String scenario, String[] roots) throws IOException {
        expectRefresh(scenario, roots);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/library/scan-refresh-links.csv")
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void avoidsRefreshRootsBehindASymbolicLink(String scenario, boolean includeOuterRoot) throws IOException {
        expectLinkedRefreshSkipped(scenario, includeOuterRoot);
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void rejectsAnExplicitFolderBehindASymbolicLink() throws IOException {
        prepareLinkedFolder();

        assertThrows(IOException.class, this::scanLinkedFolder);
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void rechecksAncestorsAboveTheOnlyRootAfterDiscovery() throws IOException {
        expectRedirectedRefreshSkipped();
    }

    @Test
    void mergesCaseVariantsOnlyWhenTheyReferToTheSameFolder() throws IOException {
        expectCaseAwareRefresh();
    }

    @Test
    void reportsForeignPathsAndScansTheAvailableFolderWithSharedTotals() throws IOException {
        expectMixedRefresh();
    }

    @Test
    void completesAnEmptyFolderWithKnownTotals() throws IOException {
        expectEmptyScan();
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void avoidsLinksEvenWhenTheTitleBecomesALinkAfterDiscovery() throws IOException {
        expectReplacedTitleSkipped();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/library/scan-cancellation.csv")
    void stopsScanningWhenCancelled(String name, int checksBeforeCancellation) {
        assertThrows(CancellationException.class, () -> scanUntilCancelled(checksBeforeCancellation), name);
    }
}
