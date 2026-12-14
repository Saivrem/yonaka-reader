package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.LibraryFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryStoreTest extends LibraryFixture {
    @Test
    void reimportPreservesIdentityTitleAndCompletionWithoutRestoringHiddenHistory() throws IOException, SQLException {
        saveHiddenProgress();
        importSeries();
        assertImported();

        markLastChapterFinished();
        renameSeries();
        removeSeries();
        assertProgressRetained();

        importSeries();
        importSeries();
        assertRestored();
        reopen();
        assertRestored();
    }

    @Test
    void resetClearsLibraryAndHistoryWithoutDeletingBooks() throws IOException, SQLException {
        saveHiddenProgress();
        importSeries();
        assertImported();

        resetLibrary();
        reopen();
        assertLibraryReset();

        importSeries();
        reopen();
        assertFreshImport();
    }

    @Test
    void overlappingImportsPreserveExistingChapterOwnership() throws IOException, SQLException {
        importSeries();
        saveVisibleProgress();
        markLastChapterFinished();
        renameBeforeOverlap();
        removeSeries();
        assertProgressRetained();

        importOverlappingBatch();
        assertOverlappingImport();
        importOverlappingBatch();

        assertOverlappingImport();
        reopen();
        assertOverlappingImport();
    }

    @Test
    void failedImportRollsBackEarlierWorksInTheBatch() throws SQLException {
        blockSecondWork();

        assertThrows(IllegalStateException.class, this::importBlockedBatch);

        assertNoStoredWorksOrChapters();
        reopen();
        assertNoStoredWorksOrChapters();
    }
}
