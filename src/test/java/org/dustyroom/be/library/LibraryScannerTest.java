package org.dustyroom.be.library;

import org.dustyroom.support.storage.ScanFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.concurrent.CancellationException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryScannerTest extends ScanFixture {
    @Test
    void groupsChildFoldersAndLooseImagesButKeepsRootArchivesSeparate() throws IOException {
        createLibraryTree();

        assertLibrary(scan());
    }

    @Test
    void rejectsCancelledScan() throws IOException {
        createLibraryTree();

        assertThrows(CancellationException.class, this::cancelBeforeScan);
    }

    @Test
    void cancellationDoesNotReturnPartialImport() throws IOException {
        createLibraryTree();

        assertThrows(CancellationException.class, this::cancelDuringScan);
    }
}
