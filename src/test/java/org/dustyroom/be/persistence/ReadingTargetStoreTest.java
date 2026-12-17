package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.ReadingTargetFixture;
import org.dustyroom.support.storage.RecentRemoval;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;
import java.sql.SQLException;

class ReadingTargetStoreTest extends ReadingTargetFixture {
    @Test
    void oneArchiveKeepsIndependentShelfFileAndFolderPositions() throws SQLException {
        saveAllPositions();

        reopen();

        assertIndependentPositions();
    }

    @Test
    void shelfAndBothFileContextsKeepTheirCoversWithoutTheOriginalVolume() throws IOException, SQLException {
        saveAllPositions();
        takeBookOffline();

        reopen();

        verifyGeneratedCovers();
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

        reimportRemovedBook();
        reopen();

        assertEditedBook();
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
    void resetDropsMetadataAndDetachesBookmarksFromDeletedChapters() throws IOException, SQLException {
        saveAllPositions();
        editMetadata();
        bookmarkAllPositions();

        store().reset();
        assertThumbnailCount(0);
        reopen();

        assertResetWithBookmarks();
    }
}
