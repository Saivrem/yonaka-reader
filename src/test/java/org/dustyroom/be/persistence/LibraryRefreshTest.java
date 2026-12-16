package org.dustyroom.be.persistence;

import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.support.storage.LibraryRefreshFixture;
import org.junit.jupiter.api.Test;

import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryRefreshTest extends LibraryRefreshFixture {
    @Test
    void upgradingAnExistingLibraryStartsWithNoRefreshFolders() throws SQLException {
        openUpgradedLibrary();

        assertUnregisteredLibrary();
        assertCurrentSchema();
        reopen();
        assertUnregisteredLibrary();
    }

    @Test
    void firstRefreshRemembersDistinctParentsOfActiveWorksEvenWhenOffline() throws SQLException {
        openUpgradedLibrary();

        LibraryRefresh refresh = store().libraryRefresh();

        assertRecoveredFolders(refresh);
        reopen();
        assertRecoveryPersisted();
    }

    @Test
    void existingSelectionsPreventRecoveryOfOtherFolders() throws SQLException {
        openUpgradedLibrary();
        rememberSelections();

        assertSelectedFoldersAndExclusions();
        reopen();
        assertSelectedFoldersAndExclusions();
    }

    @Test
    void failedRecoveryRollsBackTheFirstFolder() throws SQLException {
        openUpgradedLibrary();
        blockSecondFolder();

        assertThrows(IllegalStateException.class, store()::libraryRefresh);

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
        assertSelectedFoldersAndExclusions();

        restoreRemovedWork();

        reopen();
        assertExplicitFolders();
    }

    @Test
    void resetClearsFoldersAndExclusions() {
        prepareRemovedWork();
        rememberSelections();
        assertSelectedFoldersAndExclusions();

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
        assertSelectedFoldersAndExclusions();
    }
}
