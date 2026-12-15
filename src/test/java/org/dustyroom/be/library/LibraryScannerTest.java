package org.dustyroom.be.library;

import org.dustyroom.support.storage.ScanFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryScannerTest extends ScanFixture {
    @Test
    void groupsChildFoldersAndLooseImagesButKeepsRootArchivesSeparate() throws IOException {
        assertLibrary(scan());
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/storage/library/scan-cancellation.csv")
    void cancellationDoesNotReturnPartialImport(String name, int checksBeforeCancellation) {
        assertThrows(CancellationException.class, () -> scanUntilCancelled(checksBeforeCancellation), name);
    }
}
