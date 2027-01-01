package org.dustyroom.be.persistence;

import org.dustyroom.be.models.library.LibraryRefresh;
import org.dustyroom.be.models.library.LibrarySnapshot;
import org.dustyroom.support.storage.LibraryRefreshFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertThrows;

class LibraryRefreshTest extends LibraryRefreshFixture {
    @ParameterizedTest(name = "Replace a volume with a marked container, Refresh = {0}")
    @ValueSource(booleans = {false, true})
    void aMovedContainerCannotExposeItsArtworkThroughAnOldBookmark(boolean refresh) throws IOException {
        replaceBookmarkedVolumeWithContainer(false);

        importContainer(refresh);
        reopen();
        expectDisplacedVolume(false);

        importContainer(true);
        reopen();
        expectDisplacedVolume(false);
    }

    @Test
    void aCopiedContainerCannotExposeItsArtworkThroughAnOldBookmark() throws IOException {
        replaceBookmarkedVolumeWithContainer(true);

        importContainerCopy();
        reopen();

        expectDisplacedVolume(true);
    }

    @Test
    void reimportingAFolderKeepsItsExistingImageVolumeAndPosition() throws IOException {
        importLegacyVolume(false);

        confirmVolumeChange();

        expectLegacyVolume();
    }

    @Test
    void aStandaloneVolumeChangesToChaptersOnlyAfterConfirmation() throws IOException {
        importLegacyVolume(true);

        confirmVolumeChange();

        expectStandaloneContainer();
    }

    @Test
    void refreshPreservesTheContainerWhenCoverKeywordsAreCleared() throws IOException {
        importContainerWithArtwork();
        clearCoverKeywords();

        importContainer(true);
        reopen();

        expectUnchangedContainer();
    }

    @ParameterizedTest(name = "Archive moved = {0}")
    @ValueSource(booleans = {false, true})
    void aFreshScanDetectsChangedPagesDespiteIdenticalFileAttributes(boolean moved) throws IOException {
        importVerifiedArchive();
        replacePageKeepingAttributes(moved);

        expectReimportAtOriginalLocation();
    }

    @Test
    void losingTheArchiveAfterVerificationRollsBackTheImport() throws IOException, SQLException {
        scanThenDisconnectArchive();

        rejectIncompleteImport();
        reopen();
        assertEmptyRefresh();
    }

    @Test
    void aChapterWithoutAStoredFingerprintRequiresVerificationWhenItReturns() throws IOException {
        restoreUnverifiedArchive();

        expectReimportAtOriginalLocation();
    }

    @Test
    void recentOwnersIncludeOnlyActiveSeriesWithinTheRequestedHistoryWindow() throws SQLException {
        prepareRecentSeries();

        assertRecentSeriesWindow();

        removeSeries();
        assertOnlyDirectHistory();
    }

    @Test
    void firstRefreshRecoversDistinctParentsOfRemainingWorksEvenWhenOffline() throws SQLException {
        openUnregisteredLibrary();
        assertUnregisteredLibrary();
        assertCurrentSchema();
        reopen();
        assertUnregisteredLibrary();

        LibraryRefresh refresh = store().libraryRefresh();

        assertRecoveredFolders(refresh);
        reopen();
        assertRecoveryPersisted();
    }

    @Test
    void deletingABookReleasesItsChaptersButPreservesDistinctFoldersInSelectionOrder() throws SQLException {
        rememberSelections();
        reopen();
        assertExplicitFolders();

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
