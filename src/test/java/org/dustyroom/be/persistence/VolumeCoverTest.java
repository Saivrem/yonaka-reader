package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.VolumeCoverFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrowsExactly;

class VolumeCoverTest extends VolumeCoverFixture {
    @Test
    void openingCachesOnlyThatVolumeBeforeTheFirstRecentRequest() throws IOException {
        openVolume();

        expectOriginalCoverOffline();
    }

    @ParameterizedTest(name = "Volume PNG deleted = {0}")
    @ValueSource(booleans = {false, true})
    void reopeningTheVolumeRestoresItsCoverBeforeGoingOffline(boolean missing) throws IOException {
        openVolume();
        loseVolumeCover(missing);

        openVolume();

        expectOriginalCoverOffline();
    }

    @Test
    void recentBackfillsAnOlderPositionWithoutACachedCover() throws IOException {
        savePositionWithoutOpening();

        expectOriginalCoverSavedForOfflineUse(volumeCoverId());
    }

    @ParameterizedTest(name = "Open before Recent = {0}, same size and timestamp = {1}")
    @CsvFileSource(resources = "/storage/targets/volume-replacements.csv")
    void aReplacementBeforeRefreshCannotSupplyTheOriginalVolumesPreview(boolean open, boolean preserveAttributes)
            throws IOException {
        savePositionWithoutOpening();
        String id = volumeCoverId();
        replaceVolumeBeforeRefresh(preserveAttributes);

        expectUnverifiedCoverRejected(id, open);

        restoreVolume();
        expectOriginalCoverSavedForOfflineUse(id);
    }

    @Test
    void recentRepairsATruncatedVolumePreviewWithoutChangingTheCustomShelfCover() throws IOException {
        openVolume();
        setCustomShelfCover();
        truncateVolumeCover();

        expectOriginalCoverSavedForOfflineUse(volumeCoverId());
    }

    @Test
    void recentRetriesTheSamePreviewAfterAnotherWriterReleasesTheDatabase() throws IOException, SQLException {
        savePositionWithoutOpening();
        String id = volumeCoverId();

        expectNoPreviewWhileDatabaseBusy(id);

        expectOriginalCoverSavedForOfflineUse(id);
    }

    @Test
    void aTimestampChangeKeepsTheCachedCover() throws IOException {
        openVolume();
        String originalId = volumeCoverId();

        rescanAfterTimestampChange();

        assertEquals(originalId, volumeCoverId());
        expectOriginalCoverOffline();
    }

    @Test
    void reimportReplacesArtworkForTheSameChapterAndStartupDropsTheOldCover() throws IOException {
        openVolume();
        String originalId = volumeCoverId();

        reimportChangedVolume();

        assertNotEquals(originalId, volumeCoverId());
        expectReplacementCover();
        expectReplacementOffline(originalId);
    }

    @ParameterizedTest(name = "Old PNG removed before reimport = {0}")
    @ValueSource(booleans = {false, true})
    void aDelayedRequestCannotLoadOrRecreateAnObsoletePreview(boolean removed) throws IOException {
        String originalId = prepareOldPreview(removed);

        reimportChangedVolume();

        expectPreviewUnavailable(originalId, removed);
        expectReplacementCover();
        expectPreviewUnavailable(originalId, removed);
    }

    @Test
    void removingTheSeriesImmediatelyDeletesBothCovers() throws IOException {
        openVolume();

        removeSeries();

        assertThumbnailCount(0);
    }

    @Test
    void failedRemovalKeepsTheVolumeCoverAvailableOffline() throws IOException, SQLException {
        openVolume();
        blockRemoval();

        assertThrowsExactly(IllegalStateException.class, this::removeSeries);

        expectOriginalCoverOffline();
    }

    @Test
    void resetImmediatelyDeletesBothCovers() throws IOException {
        openVolume();

        store().reset();

        assertThumbnailCount(0);
    }
}
