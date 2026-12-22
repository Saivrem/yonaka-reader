package org.dustyroom.ui.loading;

import org.dustyroom.be.models.view.RecentBook;
import org.dustyroom.ui.support.session.RecentFixture;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.io.IOException;
import java.util.List;

class RecentBookLoaderTest extends RecentFixture {
    private RecentBookLoader loader;

    @BeforeEach
    void prepareLoader() {
        loader = new RecentBookLoader(store);
    }

    @Test
    void ungroupedHistoryShowsOnlyTheLatestSixFilesInReadingOrder() throws IOException {
        readArchivesAsFiles();

        List<RecentBook> cards = loader.load(false);

        expectLatestFiles(cards);
    }

    @Test
    void aSharedCardShowsTheLastVolumeReadThroughTheFolder() throws IOException {
        readArchivesAsFilesAndAsFolder();

        List<RecentBook> cards = loader.load(true);

        expectGroupedVolumes(cards);
    }

    @Test
    void separateFolderAndShelfCardsIdentifySameNamedFilesByVolume() throws IOException {
        readSeriesFromShelfAndFolder();

        List<RecentBook> cards = loader.load(true);

        expectNestedVolumes(cards);
    }

    @Test
    void sameNamedChaptersAtAReusedPathIdentifyTheirOwnLibraryBooks() throws IOException {
        readReplacementAtSamePath();

        List<RecentBook> cards = loader.load(true);
        expectBothLibraryBooks(cards);

        hideOriginalChapter(cards);
        expectOnlyReplacementInRecent(loader.load(true));
    }

    @Test
    void eachOpeningOfOneArchiveResumesItsOwnPositionAcrossTwoCards() throws IOException {
        readArchiveInAllContexts();

        List<RecentBook> cards = loader.load(true);

        expectSeparatePositions(cards);
    }

    @Test
    void ungroupedCardsDistinguishFileAndFolderWithoutChangingTheShelfTitle() throws IOException {
        readArchiveInAllContexts();

        List<RecentBook> cards = loader.load(false);

        expectIndividualCards(cards);
    }

    @ParameterizedTest(name = "Remove external card = {0}")
    @ValueSource(booleans = {true, false})
    void removingOneCardLeavesTheOtherInRecentAndKeepsShelfProgress(boolean removeExternal) throws IOException {
        prepareArchive(false);
        expectRenamedChapter(loader.load(true));
        openArchiveAsFileAndFolder();

        removeCard(loader.load(true), removeExternal);

        expectRemainingCard(loader.load(true), removeExternal);
    }

    @Test
    void theSixthCardKeepsBothDirectPositionsWhenTheShelfCardIsOutsideTheLimit() throws IOException {
        readArchiveInAllContexts();
        readNewerFolders();

        List<RecentBook> cards = loader.load(true);

        expectLastCardWithoutShelf(cards);
    }

    @ParameterizedTest(name = "Direct and shelf progress for {0}")
    @CsvFileSource(resources = "/session/recent-replacements.csv")
    void aDirectFileAndTheMatchingChapterKeepSeparateProgressAndCovers(
            String name, boolean grouped, boolean nested) throws IOException {
        prepareArchive(nested);
        replaceCoverAndOpenDirectly();

        List<RecentBook> cards = loader.load(grouped);

        expectFileAndChapter(cards, loader::cover, nested);
    }

    @ParameterizedTest(name = "Folder replacing archive for {0}")
    @CsvFileSource(resources = "/session/recent-replacements.csv")
    void aFolderCannotReplaceAnArchiveOnTheShelf(String name, boolean grouped, boolean nested) throws IOException {
        prepareArchive(nested);
        replaceArchiveWithImageFolder();

        List<RecentBook> cards = loader.load(grouped);

        expectUnavailableArchive(cards);
    }

    @ParameterizedTest(name = "Library volumes grouped = {0}")
    @ValueSource(booleans = {true, false})
    void recentUsesEachVolumesOwnArtworkAndLeavesTheSeriesCoverOnTheShelf(boolean grouped) throws IOException {
        prepareIllustratedSeries();
        expectSeriesCover(loader.cover(latestCard()));

        readFirstVolume();

        expectVolumeCovers(loader.load(grouped), loader::cover, grouped);
    }

    @Test
    void onlyDirectOpeningsUseArtworkBesideOrAboveTheVolume() throws IOException {
        prepareIllustratedSeries();
        readIllustratedVolumeDirectly();

        List<RecentBook> cards = loader.load(false);

        expectContextCovers(cards, loader::cover);
    }

    @ParameterizedTest(name = "Volume cover cached before redirection = {0}")
    @ValueSource(booleans = {true, false})
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void aRedirectedVolumeCannotSupplyNewArtwork(boolean cached) throws IOException {
        prepareVolumeCache(cached);
        RecentBook card = latestCard();
        redirectVolume();

        RecentBook covered = loader.cover(card);

        expectOfflineCover(covered, cached);
    }

    @ParameterizedTest(name = "Volume cover cached before disconnect = {0}")
    @ValueSource(booleans = {true, false})
    void offlineCardsShowOnlyPreviouslyCachedVolumeCovers(boolean cached) throws IOException {
        prepareVolumeCache(cached);
        RecentBook card = latestCard();

        disconnectVolume();

        expectOfflineCover(loader.cover(card), cached);
        expectOfflineCover(loader.cover(latestCard()), cached);
    }

    @Test
    void loadingACoverPreservesTheSeriesLabelAndOnlyTheChapterRead() throws IOException {
        prepareSeries();
        List<RecentBook> cards = loader.load(true);
        expectSeries(cards);

        RecentBook covered = loader.cover(cards.getFirst());

        expectSeriesCover(covered);
    }

    @Test
    void missingSourceRetainsProgressAndCanBecomeAvailableAgain() throws IOException {
        prepareMissingBook();
        expectPendingBook(latestCard(), false);

        restoreSource();
        expectPendingBook(latestCard(), true);
    }

    @Test
    void brokenCoverDoesNotDestroyHistory() throws IOException {
        prepareUnreadableArchive();

        RecentBook book = loader.cover(latestCard());

        expectMissingCover(book);
    }

    private RecentBook latestCard() {
        return loader.load(true).getFirst();
    }
}
