package org.dustyroom.ui.library;

import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.LibraryPanelFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class LibraryPanelTest extends LibraryPanelFixture {
    @ParameterizedTest(name = "{0} to {1}")
    @CsvFileSource(resources = "/ui/library-themes.csv")
    void clearingSearchRestoresFilteredBooksAfterThemeAndLanguageChanges(ViewerTheme initial, ViewerTheme selected) {
        Edt.run(() -> {
            openEmptyLibrary(initial);
            importBatch(panel::mergeWorks);
            searchUnreadBooks();
            switchTheme(selected);
            checkClearButtonTranslations();
            clearSearchAndCheckShelf();
        });
    }

    @Test
    void earlierChapterKeepsSelectionScrollOffsetAndKnownAvailability() {
        Edt.run(() -> {
            openSelectedChapterList();
            insertEarlierChapter(panel::mergeWorks);
            checkChapterPositionAndAvailability();
        });
    }

    @Test
    void lateRefreshKeepsTheChapterSelectedInANewlyImportedSeries() {
        Edt.run(() -> {
            openSelectedChapterList();
            panel.showSnapshot(beforeImport, committedSeries.getWorks(), committedSeries.getAvailable());
            checkChapterPositionAndAvailability();
        });
    }

    private void openSelectedChapterList() {
        openEmptyLibrary(ViewerTheme.LIGHT);
        panel.showSnapshot(existingSeries);
        selectChapterAndScroll();
    }

    @Test
    void importKeepsTheCurrentSearchFilterSortAndCover() {
        Edt.run(() -> {
            openEmptyLibrary(ViewerTheme.LIGHT);
            panel.showSnapshot(firstImport);
            narrowAndSortShelf();
            importBatch(panel::mergeWorks);
            checkFilteredShelf();
        });
    }

    @Test
    void returningFromReadingShowsTheBooksImportedWhileTheShelfWasHidden() {
        Edt.run(() -> {
            openEmptyLibrary(ViewerTheme.LIGHT);
            panel.showSnapshot(firstImport);
            hideShelf();
            importBatch(panel::mergeWorks);
            checkDeferredUpdate();
        });
    }

    @ParameterizedTest(name = "{0} to {1}")
    @CsvFileSource(resources = "/ui/library-themes.csv")
    void firstImportUsesTheThemeSelectedWhileTheLibraryWasEmpty(ViewerTheme initial, ViewerTheme selected) {
        Edt.run(() -> {
            openEmptyLibrary(initial);
            switchTheme(selected);
            panel.showSnapshot(firstImport);
            checkShelfBackground();
        });
    }

    @ParameterizedTest(name = "{0} to {1}")
    @CsvFileSource(resources = "/ui/library-themes.csv")
    void returningFromChaptersUsesTheThemeSelectedInDetails(ViewerTheme initial, ViewerTheme selected) {
        Edt.run(() -> {
            openEmptyLibrary(initial);
            panel.showSnapshot(firstImport);
            openChapters();
            switchTheme(selected);
            panel.showCollection();
            checkShelfBackground();
        });
    }
}
