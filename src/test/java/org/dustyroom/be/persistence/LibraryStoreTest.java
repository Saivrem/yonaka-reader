package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.LibraryFixture;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryStoreTest extends LibraryFixture {
    @Test
    void removingASeriesClearsItsProgressAndReimportCreatesNewChapters() throws IOException, SQLException {
        importSeries();
        saveVisibleProgress();
        markLastChapterFinished();
        renameSeries();

        removeSeries();
        reopen();
        assertLibraryCleared();

        reimportSeries();
        reopen();
        assertFreshImport();
    }

    @Test
    void aChapterReleasedByRemovalCanBecomeAStandaloneBook() throws IOException, SQLException {
        importSeries();
        saveVisibleProgress();
        removeSeries();

        importReleasedChapter();

        reopen();
        assertStandaloneChapter();
    }

    @Test
    void resetClearsLibraryAndHistoryWithoutDeletingBooks() throws IOException, SQLException {
        importSeries();
        saveHiddenProgress();
        assertImported();

        store().reset();
        reopen();
        assertLibraryCleared();

        reimportSeries();
        reopen();
        assertFreshImport();
    }

    @Test
    void overlappingImportsPreserveExistingChapterOwnership() throws IOException, SQLException {
        importSeries();
        saveVisibleProgress();
        markLastChapterFinished();
        renameBeforeOverlap();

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
    void addingAnEarlierChapterPreservesEditsAndKeepsHiddenHistoryOffHome() throws IOException, SQLException {
        importFirstChapter();
        saveHiddenProgress();
        assertFirstBatch();
        markLastChapterFinished();
        renameSeries();
        reopen();

        importEarlierChapter();

        assertExpandedBatch();
        reopen();
        assertExpandedSeries();
    }

    @Test
    void readingTheShelfRejectsAWorkWithNoChaptersInsteadOfHidingIt() throws SQLException {
        importSeries();
        removeAllChapters();
        reopen();

        assertThrows(IllegalArgumentException.class, store()::libraryWorks);
    }

    @Test
    void repeatingAWorkReturnsOneOwnerWithoutUnrelatedWorks() throws IOException, SQLException {
        importSeries();
        saveHiddenProgress();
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
        importFirstChapter();
        saveHiddenProgress();
        assertFirstBatch();
        blockSecondWork();

        assertThrows(IllegalStateException.class, this::importBlockedBatch);

        reopen();
        assertFirstChapterStored();
    }
}
