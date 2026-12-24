package org.dustyroom.ui.loading;

import org.dustyroom.be.models.direction.ReadingMode;
import org.dustyroom.ui.support.session.DirectBook;
import org.dustyroom.ui.support.session.NavigationFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.io.IOException;

import static org.dustyroom.be.models.state.VolumeBoundary.NEXT_VOLUME;
import static org.dustyroom.be.models.state.VolumeBoundary.WRAP;

class SessionNavigationTest extends NavigationFixture {
    @Test
    void onlyChangingTheSourcePausesTheThumbnailList() throws IOException {
        openFirstVolume();
        expectVolume(1, "first");
        expectOpenings(1);

        chooseThumbnail(2);
        expectVolume(1, "second");
        expectOpenings(1);

        setBoundary(NEXT_VOLUME);
        reader.next();
        expectVolume(2, "first");
        expectOpenings(2);
    }

    @Test
    void aThumbnailFromTheOldVolumeCannotOverrideTheNewVolumesOpeningPage() throws IOException {
        deferCallbacks();
        openFirstVolume();
        expectVolume(1, "first");

        reader.nextVolume();
        chooseThumbnail(2);

        expectVolume(2, "first");
        expectFrames(2);
        expectOpenings(2);
        expectNoErrors();
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("directBooks")
    void directNavigationStaysWithinTheSelection(DirectBook book) throws IOException {
        openSelection(book);

        followVolumesForward();
        reopenLastVolumeFromRecent(book);
        turnPagesBackToTheBeginning();
    }

    @Test
    void aDifferentSpellingOfTheSelectedImageStillOpensThatPage() throws IOException {
        openLastImageInUpperCase();

        expectSpread("second");
        expectNoErrors();
    }

    @Test
    void aDifferentSpellingOfTheSelectedArchiveKeepsItsPlaceInTheSequence() throws IOException {
        openFirstArchiveInUpperCase();
        expectSpread("first");

        reader.nextVolume();

        expectVolume(2, "first");
        expectNoErrors();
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

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/wrap-volume.csv")
    void automaticVolumeWrappingUsesTheOppositeEndOfTheBook(String name, boolean twoPages, String first, String last)
            throws IOException {
        openWrappingVolumes(twoPages);
        expectVolume(1, first);

        reader.previous();
        expectVolume(2, last);
        reader.next();
        expectVolume(1, first);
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

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/session/pending-volume.csv")
    void aSecondRequestKeepsTheLastReadableVolume(String name, String damaged, boolean waitForDecode,
                                                 String hint, String error) throws IOException {
        queueVolumeChanges(damaged, waitForDecode);

        expectVolume(2, "first");
        expectFrames(2);
        expectHints(hint);
        expectErrors(error);
        expectSecondVolumeRemembered();

        reader.next();
        expectVolume(2, "second");
        expectErrors(error);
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
        reader.previous();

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

    @ParameterizedTest(name = "{0} with {1} pages")
    @CsvFileSource(resources = "/session/pairing.csv")
    void shiftedSpreadsNavigateInBothDirections(ReadingMode mode, String book, String opening, String next,
                                                String shifted, String cover, String last) {
        openPairs(book, mode);
        expectSpread(opening);
        reader.next();
        expectSpread(next);

        reader.shiftPairing();
        expectSpread(shifted);
        reader.previous();
        expectSpread(cover);
        reader.previous();
        expectSpread(cover);

        reader.next();
        expectSpread(shifted);
        reader.next();
        expectSpread(last);
        reader.next();
        expectSpread(last);
        reader.previous();
        expectSpread(shifted);
        reader.shiftPairing();
        expectSpread(opening);
    }

    @Test
    void aFailedFacingPageLeavesTheSinglePageModeIntact() {
        openBeforeBrokenPage();

        enableSpread();
        expectErrors("navigation");
        expectFrames(1);

        showFirst();
        expectFrames(2);
        expectSpread("first");
        expectErrors("navigation");
    }

    @Test
    void aLandscapeStaysSingleAndItsFollowingPairsSurviveAShiftAndReset() {
        openLandscapeInSpreadMode();
        expectDecodes("landscapeOnly");
        expectTitle("wide");

        turnForward();
        expectTitle("portraits");
        expectSpread("afterWide");
        turnForward();
        expectSpread("finalPair");

        reader.shiftPairing();
        expectSpread("shiftedFinalPair");
        reader.shiftPairing();
        expectSpread("finalPair");

        turnBack();
        expectSpread("afterWide");
        turnForward();
        expectSpread("finalPair");
    }

    @Test
    void decodingFailureKeepsTheLastGoodFrameAndRollsBackNavigation() {
        openBeforeBrokenPage();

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
