package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.LibraryRefreshFixture;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryRefreshTest extends LibraryRefreshFixture {
    @Test
    void upgradingAnExistingLibraryStartsWithNoRefreshFolders() throws SQLException {
        preparePreviousLibrary();

        reopen();

        assertUnregisteredLibrary();
        assertCurrentSchema();
        reopen();
        assertUnregisteredLibrary();
    }

    @Test
    void duplicateSelectionsKeepTheOriginalOrderAndNestedFolders() {
        rememberSelections();

        reopen();

        assertExplicitFolders();
    }

    @Test
    void removedWorkAndAllItsChaptersStayExcludedUntilExplicitReimport() {
        prepareRemovedWork();
        rememberSelections();
        reopen();
        assertRemovedWorkExcluded();

        restoreRemovedWork();

        reopen();
        assertExplicitFolders();
    }

    @Test
    void resetClearsFoldersAndExclusions() {
        prepareRemovedWork();
        rememberSelections();
        assertRemovedWorkExcluded();

        store().reset();

        reopen();
        assertEmptyRefresh();
    }

    @Test
    void failedResetPreservesFoldersAndExclusions() throws SQLException {
        prepareRemovedWork();
        rememberSelections();
        blockReset();

        assertThrows(IllegalStateException.class, store()::reset);

        reopen();
        assertRemovedWorkExcluded();
    }
}
