package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.DirectBook;
import org.dustyroom.ui.support.session.NavigationFixture;
import org.dustyroom.ui.support.session.SpreadCase;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;

import static org.dustyroom.be.models.state.VolumeBoundary.NEXT_VOLUME;
import static org.dustyroom.be.models.state.VolumeBoundary.WRAP;

class SessionNavigationTest extends NavigationFixture {
    @ParameterizedTest(name = "{0}")
    @MethodSource("directBooks")
    void directNavigationStaysWithinTheSelection(DirectBook book) throws IOException {
        openSelection(book);

        followVolumesForward();
        reopenLastVolumeFromRecent(book);
        turnPagesBackToTheBeginning();
    }

    @Test
    void stopAndWrapStayInsideTheCurrentVolume() throws IOException {
        openFirstVolume();
        expectVolume(1, "first");
        reader.previous();
        expectVolume(1, "first");
        expectHints("first");
        reader.last();
        expectVolume(1, "second");
        reader.next();
        expectHintsAfterStop();

        setBoundary(WRAP);
        reader.next();
        expectVolume(1, "first");
        reader.previous();
        expectVolume(1, "second");
        expectHints("both");
    }

    @Test
    void continuingAcrossArchivesStopsAtBothEndsOfTheFolder() throws IOException {
        openFirstVolume();
        setBoundary(NEXT_VOLUME);
        expectVolume(1, "first");

        reader.previous();
        expectVolume(1, "first");
        expectHints("bookStart");
        reader.last();
        reader.next();
        expectVolume(2, "first");
        reader.last();
        expectVolume(2, "second");
        reader.next();
        expectVolume(2, "second");
        expectHints("bookLimits");
    }

    @Test
    void automaticVolumeWrappingUsesTheOppositeEndOfTheBook() throws IOException {
        openFirstVolume();
        enableAutomaticVolumeWrapping();
        expectVolume(1, "first");

        reader.previous();
        expectVolume(2, "second");
        reader.next();
        expectVolume(1, "first");
        expectHints("none");
    }

    @Test
    void repeatedBoundaryCommandsKeepTheDisplayedFrame() throws IOException {
        openFirstVolume();
        expectVolume(1, "first");

        reader.previousVolume();
        reader.previousVolume();

        expectVolume(1, "first");
        expectFrames(1);
        expectHints("bookStart");
    }

    @Test
    void reachingTheBookBoundaryDoesNotLoseAPendingVolumeChange() throws IOException {
        deferCallbacks();
        openFirstVolume();
        expectVolume(1, "first");

        reader.nextVolume();
        reader.nextVolume();

        expectVolume(2, "first");
        expectHints("bookEnd");
        expectNoErrors();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/damaged-volume.csv")
    void aDamagedOpeningSpreadLeavesTheCurrentArchiveReadable(String name, boolean automatic, int attempts,
                                                             int brokenPage, boolean twoPage, String first,
                                                             String last, String error) throws IOException {
        openBeforeDamagedArchive(brokenPage, twoPage);
        readFirstVolume(first, last);

        advanceToDamagedVolume(automatic, attempts);

        checkFailedSwitch(first, last, error);
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/rejected-volume.csv")
    void failureToOpenAnotherDocumentLeavesTheCurrentVolumeReadable(String name, String first, String rejected,
                                                                    boolean automatic, String error) throws IOException {
        openBeforeRejectedDocument(first, rejected);
        readFirstVolume("first", "second");

        advanceToDamagedVolume(automatic, 1);

        checkFailedSwitch("first", "second", error);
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

    @ParameterizedTest(name = "{0}")
    @MethodSource("landscapeTurns")
    void turningBackFromALandscapeRestoresTheSamePortraitSpreads(SpreadCase pages) {
        preparePairs(pages);
        openBook();
        expectPair("opening");

        readToLandscape();
        returnToOpeningSpread();
    }
}
