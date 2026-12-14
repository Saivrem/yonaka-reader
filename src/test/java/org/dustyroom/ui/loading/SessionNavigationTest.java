package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.NavigationFixture;
import org.dustyroom.ui.support.session.SpreadCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;

import static org.dustyroom.be.models.state.VolumeBoundary.NEXT_VOLUME;
import static org.dustyroom.be.models.state.VolumeBoundary.WRAP;

class SessionNavigationTest extends NavigationFixture {
    @Test
    void adjacentVolumeNavigationStopsAtBothEndsAndRespectsStopSetting() throws IOException {
        openFirstVolume();
        reader.previous();
        expectVolume(1, "first");
        reader.last();
        expectVolume(1, "second");
        expectHints("first");

        reader.next();
        expectHintsAfterStop();

        setBoundary(NEXT_VOLUME);
        reader.next();
        expectVolume(2, "first");
        reader.last();
        reader.next();
        expectVolume(2, "second");

        reader.first();
        reader.previous();
        expectVolume(1, "second");
        reader.first();
        reader.previous();
        expectVolume(1, "first");

        setBoundary(WRAP);
        reader.previous();
        expectVolume(1, "second");
        reader.next();
        expectVolume(1, "first");
        expectHints("both");
    }

    @Test
    void animatedPagesFollowSpreadOrderAndStaleResultsAreDiscarded() {
        deferCallbacks();
        prepare("animated");
        openBook();
        finishRequests();

        reader.toggleTwoPageMode();
        expectAnimation("manga");
        reader.setComicsReadingMode();
        expectAnimation("comics");

        reader.first();
        runWorker();
        expectAnimations(3);
        reader.goToPage(3);
        expectRange(3, 3);
        expectAnimations(3);
    }

    @Test
    void publishesPageRangesAndModesAndValidatesPageJumps() {
        prepare("four");
        openBook();
        expectSpread("first");
        expectPageCount(4);

        reader.goToPage(2);
        reader.toggleTwoPageMode();
        reader.setComicsReadingMode();
        expectSpread("comicsPair");

        reader.goToPage(0);
        finishRequests();
        reader.goToPage(5);
        finishRequests();
        expectFrames(2);
        expectErrors("range");

        reader.goToPage(4);
        expectSpread("comicsEnd");
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("pairings")
    void shiftedSpreadsNavigateInBothDirections(SpreadCase pairing) {
        preparePairs(pairing);
        openBook();
        expectRange(1, 2);
        reader.next();
        expectRange(3, 4);

        reader.shiftPairing();
        expectRange(2, 3);
        reader.previous();
        expectRange(1, 1);
        reader.previous();
        expectRange(1, 1);

        reader.next();
        expectRange(2, 3);
        reader.next();
        expectRange(pairing.getLastPair());
        reader.next();
        expectRange(pairing.getLastPair());
        reader.previous();
        expectRange(2, 3);
        reader.shiftPairing();
        expectRange(1, 2);
    }

    @Test
    void shiftedLandscapePairIsSplitIntoTwoSinglePages() {
        prepare("cover");
        openBook();
        reader.toggleTwoPageMode();
        reader.shiftPairing();
        expectRange(1, 1);
        reader.next();
        expectRange(2, 2);
        reader.next();
        expectRange(3, 3);
        reader.previous();
        expectRange(2, 2);
    }

    @Test
    void portraitSpreadAdvancesByTwoAndPreviousRestoresItsAnchor() {
        prepare("trilogy");
        openBook();
        runInteractive();
        reader.toggleTwoPageMode();
        runInteractive();
        expectTitle("portraits");

        reader.next();
        runInteractive();
        expectTitle("latest");
        reader.previous();
        runInteractive();
        expectTitle("portraits");
    }

    @Test
    void landscapePageRemainsSingleInTwoPageMode() {
        prepare("landscape");
        openBook();
        runInteractive();
        reader.toggleTwoPageMode();
        runInteractive();
        expectLoads(2, 0);
        expectTitle("wide");

        reader.next();
        runInteractive();
        expectTitle("portrait");
    }

    @Test
    void decodingFailureKeepsTheLastGoodFrameAndRollsBackNavigation() {
        prepare("damaged");
        breakPage(2);
        openBook();
        runInteractive();
        expectFrames(1);

        reader.next();
        runInteractive();
        expectFrames(1);
        expectErrors("navigation");
        expectTitle("lastGood");

        reader.first();
        runInteractive();
        expectFrames(2);
        expectTitle("lastGood");
    }
}
