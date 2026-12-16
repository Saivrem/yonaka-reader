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
        assertOnlyStandaloneAdded();
        assertOverlappingImport();
        importOverlappingBatch();
        assertNoPathsAddedAgain();
        assertOverlappingImport();
        reopen();
        assertOverlappingImport();
    }

    @Test
    void laterBatchReturnsTheCompleteRestoredWorkWithOnlyTheNewPath() throws IOException, SQLException {
        saveHiddenProgress();
        importFirstChapter();
        assertFirstBatch();
        markLastChapterFinished();
        renameSeries();
        removeSeries();
        reopen();

        importEarlierChapter();

        assertExpandedBatch();
        reopen();
        assertRestored();
    }

    @Test
    void repeatingAWorkReturnsOneOwnerWithoutUnrelatedWorks() throws IOException, SQLException {
        saveHiddenProgress();
        importSeries();
        addUnrelatedWork();
        reopen();

        repeatSeries();

        assertOnlyExistingSeriesReported();
    }

    @Test
    void failedImportRollsBackEarlierWorksInTheBatch() throws SQLException {
        blockSecondWork();

        assertThrows(IllegalStateException.class, this::importBlockedBatch);

        assertNoStoredWorksOrChapters();
        reopen();
        assertNoStoredWorksOrChapters();
    }

    @Test
    void failedBatchKeepsThePreviouslyCommittedChapter() throws IOException, SQLException {
        saveHiddenProgress();
        importFirstChapter();
        assertFirstBatch();
        blockSecondWork();

        assertThrows(IllegalStateException.class, this::importBlockedBatch);

        reopen();
        assertFirstChapterStored();
    }
}
