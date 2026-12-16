package org.dustyroom.be.persistence;

import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.support.storage.LibraryRefreshFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;

import java.io.IOException;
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
    void refreshOfAPortableProfileKeepsForeignParentsAndFindsTheLocalFolder() throws SQLException {
        openPortableLibrary();

        LibraryRefresh refresh = store().libraryRefresh();

        assertPortableFolders(refresh);
        reopen();
        assertPortableFolders(store().libraryRefresh());
    }

    @Test
    void unreadableSelectionsStillPreventImplicitRecovery() throws SQLException {
        registerOnlyUnreadableFolders();

        LibraryRefresh refresh = store().libraryRefresh();

        assertOnlyUnreadableFolders(refresh);
    }

    @Test
    void aMalformedSourceDoesNotPreventInspectionOfOtherChapters() throws IOException {
        prepareAvailabilityCheck();

        LibrarySnapshot snapshot = inspectLibrary();

        assertOnlyReadableChapterAvailable(snapshot);
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void aStoredChapterBehindARedirectedParentStaysUnavailable() throws IOException {
        redirectParentOfStoredChapter();

        LibrarySnapshot snapshot = inspectLibrary();

        assertRedirectedChapterUnavailable(snapshot);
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
    void duplicateSelectionsKeepTheOriginalOrderAndNestedFolders() throws SQLException {
        rememberSelections();

        reopen();

        assertExplicitFolders();
    }

    @Test
    void removedWorkAndAllItsChaptersStayExcludedUntilExplicitReimport() throws SQLException {
        prepareRemovedWork();
        rememberSelections();
        reopen();
        assertSelectedFoldersAndExclusions();

        restoreRemovedWork();

        reopen();
        assertExplicitFolders();
    }

    @Test
    void resetClearsFoldersAndExclusions() throws SQLException {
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
