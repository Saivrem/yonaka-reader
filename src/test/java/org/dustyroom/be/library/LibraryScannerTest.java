package org.dustyroom.be.library;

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
    @MethodSource("refreshCases")
    void refreshesEachPathOnceWithSharedTotals(String scenario, String[] roots) throws IOException {
        expectRefresh(scenario, roots);
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void avoidsNestedRefreshRootsBehindASymbolicLink() throws IOException {
        expectLinkedRefreshSkipped();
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
