package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.VolumeCoverFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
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

        restartOffline();

        expectOriginalCover();
    }

    @ParameterizedTest(name = "{0} PNG")
    @ValueSource(strings = {"empty", "missing"})
    void reopeningTheVolumeRestoresItsCoverBeforeGoingOffline(String condition) throws IOException {
        openVolume();
        loseVolumeCover(condition);

        openVolume();
        restartOffline();

        expectOriginalCover();
    }

    @Test
    void recentBackfillsAnOlderPositionWithoutACachedCover() throws IOException {
        savePositionWithoutOpening();

        expectOriginalCover();
        restartOffline();
        expectOriginalCover();
    }

    @Test
    void aTimestampChangeKeepsTheCachedCover() throws IOException {
        openVolume();
        String originalId = volumeCoverId();

        rescanAfterTimestampChange();
        assertEquals(originalId, volumeCoverId());
        restartOffline();

        expectOriginalCover();
    }

    @Test
    void reimportReplacesArtworkForTheSameChapterAndStartupDropsTheOldCover() throws IOException {
        openVolume();
        String originalId = volumeCoverId();

        reimportChangedVolume();
        assertNotEquals(originalId, volumeCoverId());
        expectReplacementCover();
        restartOffline();

        expectReplacementCover();
    }

    @ParameterizedTest(name = "Old PNG removed before reimport = {0}")
    @ValueSource(booleans = {false, true})
    void aDelayedRequestCannotLoadOrRecreateAnObsoletePreview(boolean removed) throws IOException {
        openVolume();
        String originalId = volumeCoverId();
        if (removed) {
            loseVolumeCover("missing");
        }

        reimportChangedVolume();

        expectObsoleteCoverIgnored(originalId, removed);
        expectReplacementCover();
        expectObsoleteCoverIgnored(originalId, removed);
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
        restartOffline();

        expectOriginalCover();
    }

    @Test
    void resetImmediatelyDeletesBothCovers() throws IOException {
        openVolume();

        store().reset();

        assertThumbnailCount(0);
    }
}
