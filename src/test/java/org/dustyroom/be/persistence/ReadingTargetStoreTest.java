package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.JdbcFault;
import org.dustyroom.support.storage.ReadingTargetFixture;
import org.dustyroom.support.storage.RecentRemoval;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.dustyroom.support.storage.FailingConnection.failTransaction;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class ReadingTargetStoreTest extends ReadingTargetFixture {
    @Test
    void oneArchiveKeepsIndependentShelfFileAndFolderPositions() throws SQLException {
        saveAllPositions();

        reopen();

        assertIndependentPositions();
    }

    @Test
    void resumingAHiddenChapterRestoresItAheadOfTheSameArchiveOpenedDirectly() throws SQLException {
        hideChapterAfterDirectRead();

        resumeChapter();
        reopen();

        assertRestoredHistory();
    }

    @Test
    void shelfAndBothFileContextsKeepTheirCoversWithoutTheOriginalVolume() throws IOException, SQLException {
        saveAllPositions();
        takeBookOffline();

        reopen();

        verifyGeneratedCovers();
    }

    @Test
    void savedKeywordsApplyToNewPreviewsWithoutReplacingACachedShelfCover() throws IOException, SQLException {
        addArtworkAndSaveKeywords();
        reopen();

        repeatImport();
        saveAllPositions();

        verifyNewPreviews();
    }

    @ParameterizedTest
    @ValueSource(strings = {"file", "folder"})
    void changedMarkerStartsFreshAtTheSamePath(String opening) throws IOException, SQLException {
        replaceDirectBook(opening);

        checkReplacementBeforeOpening();
        openReplacement();
        reopen();

        checkReplacementAfterOpening();
    }

    @Test
    void aFailedReplacementKeepsThePreviousPositionAndArtwork() throws IOException, SQLException {
        replaceDirectBook("file");
        blockReplacement();

        assertThrowsExactly(IllegalStateException.class, this::openReplacement);
        reopen();

        checkReplacementBeforeOpening();
    }

    @Test
    void editingOnlyTheTextKeepsTheOriginalThumbnail() throws IOException {
        renameOnly();

        reopen();

        assertSameArtwork();
    }

    @Test
    void aRepeatImportRepairsAMissingPng() throws IOException {
        removeAndRediscoverCover();
    }

    @ParameterizedTest(name = "{0} PNG")
    @ValueSource(strings = {"missing", "empty"})
    void reopeningTheSameFileRepairsArtworkOncePerOpening(String condition) throws IOException {
        loseDirectCover(condition);

        reopenDirectCover();
    }

    @Test
    void aFailedThumbnailWriteKeepsTheOpeningWithoutPublishingAnUnsavedPreview() throws IOException {
        openDirectlyWithBlockedThumbnails();

        reopen();

        assertDirectPositionWithoutPreview();
    }

    @Test
    void aCommittedCoverReplacesTheEmptyFileAndReportsAConnectionFailure() throws IOException, SQLException {
        emptyShelfCover();

        failTransaction(database, JdbcFault.CLEANUP, connection ->
                new ThumbnailStore(connection, new ThumbnailFiles(database)).ensure(initial));

        assertRegeneratedCover();
    }

    @Test
    void startupCollectsOnlyUnreferencedReaderFiles() throws IOException {
        leaveOrphanAndUnmanagedFile();

        reopen();

        expectOnlyManagedOrphanRemoved();
    }

    @Test
    void failedThumbnailWriteRollsBackTheMetadataEdit() throws IOException {
        failThumbnailWrite();

        reopen();

        assertSameArtwork();
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void redirectedThumbnailsCannotBeReadOverwrittenOrCleaned() throws IOException {
        redirectThumbnails();

        reopen();

        assertRedirectIgnored();
    }

    @Test
    void editedMetadataAndPngSurviveRestartAndReimport() throws IOException, SQLException {
        saveAllPositions();
        editMetadata();
        reopen();
        assertEditedBook();

        repeatImport();
        reopen();

        assertEditedBook();
    }

    @Test
    void deletingAWorkRemovesOnlyTheShelfContextAndItsPng() throws IOException, SQLException {
        prepareRemoval();

        removeWork();

        assertWorkRemoved();
        reopen();
        assertWorkRemoved();
    }

    @Test
    void reimportBuildsNewArtworkWithoutResumingTheRemovedBook() throws IOException, SQLException {
        prepareRemoval();
        removeWork();

        repeatImport();
        reopen();

        assertReimportedArtwork();
    }

    @Test
    void failedWorkDeletionKeepsTheCoverAndLinkedReadingData() throws IOException, SQLException {
        prepareRemoval();
        blockRemoval();

        assertThrowsExactly(IllegalStateException.class, this::removeWork);
        reopen();

        assertFailedRemoval();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("removals")
    void removingHistoryAffectsOnlySelectedTargets(RecentRemoval removal) throws IOException, SQLException {
        saveAllPositions();
        editMetadata();
        bookmarkAllPositions();

        removeHistory(removal);
        reopen();

        assertRemainingTargets(removal);
    }

    @Test
    void resetClearsBookmarksAndPositionsForShelfFileAndFolder() throws IOException, SQLException {
        prepareRemoval();

        store().reset();

        assertAllTargetsCleared();
        reopen();
        assertAllTargetsCleared();
    }

    @Test
    void failedResetRestoresShelfAndDirectBookmarksWithTheirPositions() throws IOException, SQLException {
        prepareRemoval();
        blockRemoval();

        assertThrowsExactly(IllegalStateException.class, store()::reset);
        reopen();

        assertFailedRemoval();
    }
}
