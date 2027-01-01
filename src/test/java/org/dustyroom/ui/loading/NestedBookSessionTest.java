package org.dustyroom.ui.loading;

import org.dustyroom.ui.support.session.NestedBookFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.DisabledOnOs;
import org.junit.jupiter.api.condition.OS;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

import java.io.IOException;

class NestedBookSessionTest extends NestedBookFixture {
    @Test
    void disablingCoverSearchDuringReadingKeepsTheChapterOrder() throws IOException {
        openFirstChapter();
        clearCoverKeywords();

        tryNextChapter();

        expectNextChapter();
    }

    @Test
    void allChaptersBecomeUnavailableWhenTheContainerGoesOffline() throws IOException {
        importBook("wrapped");
        expectContainerAvailability(true);
        disconnectArchive();
        expectContainerAvailability(false);
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void anExplicitlySelectedLinkOpensTheChapter() throws IOException {
        selectLink();
        readDirectly();
    }

    @Test
    @DisabledOnOs(value = OS.WINDOWS, disabledReason = "Creating symbolic links can require elevated rights on Windows")
    void aContainerSelectedThroughAnAliasOfItsFolderCanChangeChapters() throws IOException {
        selectThroughFolderLink();
        readDirectly();
    }

    @Test
    void fileAndShelfResumeIndependentChaptersAcrossRestart() throws IOException {
        importBook("wrapped");
        readDirectly();
        readSecondChapterOnShelf();
        restartReader();

        resumeFileAndShelf();
        expectFourPositions();
    }

    @Test
    void bookmarksAndRecentReopenTheExactChapterWithMatchingPageNames() throws IOException {
        importBook("wrapped");
        bookmarkMatchingPages();
        restartReader();

        readBookmarksAndRecent();
    }

    @Test
    void aBrokenChapterLeavesThePreviousPageReadable() throws IOException {
        openBrokenBook();
        tryNextChapter();

        expectUnchangedPageAndPosition();
        readPreviousPage();
    }

    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/books/nested/covers.csv")
    void shelfArtworkAndFirstPageAreDifferentCommands(String book, String cover) throws IOException {
        importBook(book);
        expectShelfArtwork(cover);
        expectFirstPage();
    }
}
