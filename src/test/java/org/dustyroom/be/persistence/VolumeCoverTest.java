package org.dustyroom.be.persistence;

import org.dustyroom.support.storage.VolumeCoverFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.sql.SQLException;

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

        rescanAfterTimestampChange();
        restartOffline();

        expectOriginalCover();
    }

    @Test
    void reimportReplacesArtworkForTheSameChapterAndStartupDropsTheOldCover() throws IOException {
        openVolume();

        reimportChangedVolume();
        expectReplacementCover();
        restartOffline();

        expectReplacementCover();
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
