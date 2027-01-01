package org.dustyroom.ui.navigation;

import org.dustyroom.be.models.direction.Direction;
import org.dustyroom.ui.support.files.BookProbeFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;

class BookProbeTest extends BookProbeFixture {
    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "A colon is not allowed in a Windows file name")
    void relativeImageNameCannotBeConfusedWithAChapterKey() {
        selectRelativeImage("zip:demo.png");

        expectAbsoluteImagePath();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/container-positions.csv")
    void resumesOnlyAChapterAvailableUnderTheSelectedRoot(String name, String open, String previous, String savedEntry,
                                                         String file, String entry, String root) throws IOException {
        prepareSeries();

        selectSource(open, previous, savedEntry);

        expectTarget(file, entry, root);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/container-moves.csv")
    void crossesTheContainerBoundaryOnlyFromTheParentFolder(String name, String open, String previous,
                                                           String savedEntry, Direction direction, boolean wrap,
                                                           String file, String entry, String root) throws IOException {
        prepareSeries();
        selectSource(open, previous, savedEntry);

        move(direction, wrap);

        expectTarget(file, entry, root);
    }

    @Test
    void navigatingFromASiblingCanLeaveTheLastChapterAndReturn() throws IOException {
        prepareSeries();
        selectSource("01.zip", null, null);

        crossChapters(Direction.NEXT);
        expectTarget("03.CBZ", null, null);
        crossChapters(Direction.PREV);
        expectTarget("01.zip", null, null);
    }

    @Test
    void enteringTheFirstContainerLeavesALaterBrokenArchiveUnopened() throws IOException {
        prepareSeries();
        addBrokenNeighbor();
        selectSource(".", null, null);

        move(Direction.NEXT, false);

        expectTarget("02.cbz", "Book/5.zip", ".");
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void onlyTheExplicitContainerSelectionFollowsItsLink() throws IOException {
        selectNestedVolume();

        redirectVolume();

        expectAccess(false);
    }

    @ParameterizedTest(name = "Volume replaced by a link: {0}")
    @ValueSource(strings = {"cover", "image-covers"})
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void onlyAnExplicitSelectionMayFollowTheLinkedVolume(String example) throws IOException {
        selectVolume(example);

        redirectVolume();

        expectAccess(false);
    }
}
