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
        expectSpread("animationEnd");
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
        expectPair("opening");
        reader.next();
        expectPair("next");

        reader.shiftPairing();
        expectPair("shifted");
        reader.previous();
        expectPair("cover");
        reader.previous();
        expectPair("cover");

        reader.next();
        expectPair("shifted");
        reader.next();
        expectPair("last");
        reader.next();
        expectPair("last");
        reader.previous();
        expectPair("shifted");
        reader.shiftPairing();
        expectPair("opening");
    }

    @Test
    void shiftedLandscapePairIsSplitIntoTwoSinglePages() {
        prepare("cover");
        openBook();
        reader.toggleTwoPageMode();
        reader.shiftPairing();
        expectSpread("shiftedCover");
        reader.next();
        expectSpread("shiftedLandscape");
        reader.next();
        expectSpread("afterLandscape");
        reader.previous();
        expectSpread("shiftedLandscape");
    }

    @Test
    void portraitSpreadAdvancesByTwoAndPreviousRestoresItsAnchor() {
        prepare("trilogy");
        openAndDecode();
        enableSpread();
        expectTitle("portraits");

        turnForward();
        expectTitle("latest");
        turnBack();
        expectTitle("portraits");
    }

    @Test
    void landscapePageRemainsSingleInTwoPageMode() {
        prepare("landscape");
        openAndDecode();
        enableSpread();
        expectDecodes("landscapeOnly");
        expectTitle("wide");

        turnForward();
        expectTitle("portrait");
    }

    @Test
    void decodingFailureKeepsTheLastGoodFrameAndRollsBackNavigation() {
        prepare("damaged");
        breakPage(2);
        openAndDecode();
        expectFrames(1);

        turnForward();
        expectFrames(1);
        expectErrors("navigation");
        expectDecodes("failedTurn");
        expectTitle("lastGood");

        turnForward();
        expectDecodes("retriedTurn");
        expectFrames(1);
        expectErrors("retry");
        expectTitle("lastGood");

        showFirst();
        expectFrames(2);
        expectTitle("lastGood");
    }
}
