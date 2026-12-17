package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.SeriesNavigationFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;

import static org.dustyroom.be.models.state.VolumeBoundary.NEXT_VOLUME;
import static org.dustyroom.be.models.state.VolumeBoundary.WRAP;

class SeriesNavigationTest extends SeriesNavigationFixture {
    @Test
    void zipAndCbzSkipAnImportedPdfUnderAMacOsMetadataPrefix() throws IOException {
        importSeriesWithPdf();
        selectChapter("fourth");

        reader.nextVolume();
        expectChapter("fifth");
        reader.previousVolume();
        expectChapter("fourth");

        setBoundary(NEXT_VOLUME);
        turnPastEnd();
        expectChapter("fifth");
        reader.previous();
        expectLastPage("fourth");
    }

    @Test
    void manualSwitchesStopAtBothEndsOfTheSeriesWithoutReloading() throws IOException {
        importSeries();
        selectChapter("first");
        reader.last();
        expectLastPage("first");
        expectBookBoundary(reader::previousVolume, "bookStart");

        selectChapter("last");
        expectBookBoundary(reader::nextVolume, "bookLimits");
    }

    @Test
    void manualSwitchesWrapInLibraryOrderWhenEnabled() throws IOException {
        importSeries();
        selectChapter("first");
        enableVolumeWrapping();

        reader.previousVolume();
        expectChapter("last");
        reader.nextVolume();
        expectChapter("first");
    }

    @Test
    void stopAndWrapRemainLocalToTheOpenChapter() throws IOException {
        importSeries();
        selectChapter("fourth");

        turnPastEnd();
        expectLastPage("fourth");
        setBoundary(WRAP);
        reader.next();
        expectChapter("fourth");
    }

    @Test
    void openingTheSameFileDirectlyDropsTheLibraryOrder() throws IOException {
        importSeries();
        selectChapter("fourth");

        openDirectly("fourth");
        expectBookBoundary(reader::nextVolume, "bookEnd");

        reader.previousVolume();
        expectChapter("first");
    }

    @Test
    void recentSelectionWithoutALibraryEntryUsesItsFolder() {
        selectChapter("first");

        reader.nextVolume();

        expectChapter("fourth");
    }

    @Test
    void aSingleImportedChapterDoesNotLeadToAnUnrelatedArchiveBesideIt() {
        registerOnly("first");
        selectChapter("first");
        enableVolumeWrapping();
        expectBookBoundary(reader::previousVolume, "bookStart");

        setBoundary(NEXT_VOLUME);
        reader.last();
        expectLastPage("first");
        expectBookBoundary(reader::next, "bookLimits");
    }

    @Test
    void aChapterThatWentOfflineIsSkippedUntilItReturns() throws IOException {
        importSeries();
        selectChapter("fourth");
        disconnectChapter("fifth");

        reader.nextVolume();
        expectChapter("last");
        reconnectChapter("fifth");
        reader.previousVolume();
        expectChapter("fifth");
    }

    @Test
    void aFlatBookAlreadyOpenOnTheShelfPicksUpItsFirstVolumeDuringImport() throws IOException {
        openFlatBook();

        importSeries();
        reader.nextVolume();

        expectChapter("first");
    }

    @Test
    void volumeNavigationSkipsImageFoldersThatHaveLostTheirPages() throws IOException {
        openImageSeriesWithEmptyMiddleVolume();

        reader.nextVolume();
        expectSecondOfFormat();
        reader.previousVolume();
        expectFirstOfFormat();
        setBoundary(NEXT_VOLUME);
        turnPastEnd();
        expectSecondOfFormat();
    }

    @Test
    void aRefreshDuringReadingCanExtendTheCurrentSeries() throws IOException {
        disconnectChapter("fifth");
        importSeries();
        selectChapter("fourth");
        reconnectChapter("fifth");
        importSeries();

        reader.nextVolume();

        expectChapter("fifth");
    }

    @Test
    void switchingChaptersRestoresTheSavedPageAndReadingMode() throws IOException {
        importSeries();
        saveChapterPosition();
        selectChapter("fourth");

        reader.nextVolume();

        expectSavedPosition();
    }

    @ParameterizedTest
    @MethodSource("legacyFormats")
    void oldMixedSeriesOnlyNavigateWithinTheSelectedFormat(String format) throws IOException {
        importMixedSeries(format);
        selectFirstOfFormat();

        reader.nextVolume();
        expectSecondOfFormat();
        reader.previousVolume();
        expectFirstOfFormat();
        setBoundary(NEXT_VOLUME);
        turnPastEnd();
        expectSecondOfFormat();
    }
}
