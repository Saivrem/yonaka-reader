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
    void recentOwnersIncludeOnlyActiveSeriesWithinTheRequestedHistoryWindow() throws SQLException {
        prepareRecentSeries();

        assertRecentSeriesWindow();

        removeSeries();
        assertOnlyDirectHistory();
    }

    @Test
    void importedWorksAloneDoNotRegisterRefreshFolders() throws SQLException {
        openUnregisteredLibrary();

        assertUnregisteredLibrary();
        assertCurrentSchema();
        reopen();
        assertUnregisteredLibrary();
    }

    @Test
    void firstRefreshRecoversDistinctParentsOfRemainingWorksEvenWhenOffline() throws SQLException {
        openUnregisteredLibrary();

        LibraryRefresh refresh = store().libraryRefresh();

        assertRecoveredFolders(refresh);
        reopen();
        assertRecoveryPersisted();
    }

    @Test
    void deletingABookReleasesItsChaptersButPreservesExplicitFolders() throws SQLException {
        rememberSelections();

        prepareRemovedWork();
        reopen();

        assertExplicitFolders();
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
        openUnregisteredLibrary();
        rememberSelections();

        assertExplicitFolders();
        reopen();
        assertExplicitFolders();
    }

    @Test
    void failedRecoveryRollsBackTheFirstFolder() throws SQLException {
        openUnregisteredLibrary();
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
    void resetClearsFoldersAndChapterOwners() throws SQLException {
        prepareRemovedWork();
        rememberSelections();
        assertExplicitFolders();

        store().reset();

        reopen();
        assertEmptyRefresh();
    }

    @Test
    void failedResetPreservesFoldersAndChapterOwners() throws SQLException {
        prepareRemovedWork();
        rememberSelections();
        blockReset();

        assertThrows(IllegalStateException.class, store()::reset);

        reopen();
        assertExplicitFolders();
    }
}
