package org.dustyroom.ui.library;

import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.LibraryPanelFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class LibraryPanelTest extends LibraryPanelFixture {
    @Test
    void restoringTheWindowResumesTheInterruptedUnavailableFilter() {
        interruptFilterCheck(this::showUncheckedShelf);

        restoreWindow();

        expectUnavailableResult(() -> panel.pendingChecks().isEmpty());
    }

    @ParameterizedTest(name = "Partial import while {0}")
    @ValueSource(strings = {"hidden", "filtered"})
    void partialImportDefersOtherChaptersUntilTheSeriesAppears(String visibility) {
        Edt.run(() -> {
            prepareSplitImport(visibility);
            commitFirstBatch(controller::committed);
            assertTrue(panel.pendingChecks().isEmpty());

            revealSeries();

            expectPendingSeries(panel.pendingChecks());
            openChapters();
            expectPendingSeries(panel.pendingChecks());
            panel.applyChecks(checkedSeries());
            expectAllChaptersAvailable();
            assertTrue(panel.pendingChecks().isEmpty());
        });
    }

    @Test
    void disconnectingASplitSeriesInvalidatesEarlierBatchResults() {
        Edt.run(() -> {
            prepareSplitImport("hidden");
            commitFirstBatch(controller::committed);
            revealSeries();
            openChapters();

            panel.applyChecks(disconnectedSeries());

            expectDisconnectedSeries();
            assertTrue(panel.pendingChecks().isEmpty());
        });
    }

    @Test
    void theLastImportBatchCompletesTheBookWithoutAnotherInspection() {
        Edt.run(() -> {
            prepareSplitImport("hidden");
            commitFirstBatch(controller::committed);

            commitLastBatch(controller::committed);

            revealSeries();
            assertTrue(panel.pendingChecks().isEmpty());
            openChapters();
            expectAllChaptersAvailable();
        });
    }

    @Test
    void anUninspectedCardBecomesReadableWhenItsCheckCompletes() {
        Edt.run(() -> {
            showUncheckedShelf();
            checkPendingCard();
            assertEquals(firstImport.getWorks(), panel.pendingChecks());

            panel.applyChecks(firstImport);

            checkOriginalCard();
            assertTrue(panel.pendingChecks().isEmpty());
        });
    }

    @Test
    void unavailableFilterExcludesUncheckedBooksUntilTheResultArrives() {
        Edt.run(() -> {
            showUncheckedShelf();
            selectUnavailable();
            checkNoCards();
            assertEquals(firstImport.getWorks(), panel.pendingChecks());

            panel.applyChecks(firstImport);

            checkNoCards();
            assertTrue(panel.pendingChecks().isEmpty());
        });
    }

    @Test
    void hiddenShelfDefersCheckingTheCollection() {
        Edt.run(() -> {
            showUncheckedShelf();
            hideShelf();

            assertTrue(panel.inspectionTargets(firstImport.getWorks()).isEmpty());
        });
    }

    private void showUncheckedShelf() {
        openEmptyLibrary(ViewerTheme.LIGHT);
        panel.showSnapshot(firstImport.getWorks(), beforeImport, beforeImport.getWorks(), beforeImport.getAvailable());
    }

    @ParameterizedTest(name = "Unavailable book in {0}")
    @CsvFileSource(resources = "/ui/library-unavailable.csv")
    void disconnectingTheOnlyChapterDisablesReadingUntilRefresh(String language, String status, String refresh) {
        Edt.run(() -> {
            openEmptyLibrary(ViewerTheme.DARK);
            panel.showSnapshot(firstImport);
            openChapters();

            panel.showSnapshot(interrupted);
            selectLanguage(language);
            checkOfflineCard(status, refresh);

            panel.showSnapshot(firstImport);
            openChapters();
            checkUnavailableHint(false);
        });
    }

    @ParameterizedTest(name = "Changed book in {0}")
    @CsvFileSource(resources = "/ui/library-reimport.csv")
    void changedStructureRequiresReimportEvenWhenTheFileExists(String language, String status, String action) {
        Edt.run(() -> {
            openEmptyLibrary(ViewerTheme.LIGHT);
            panel.showSnapshot(interrupted);
            selectLanguage(language);

            checkBrokenCard(status, action);
        });
    }

    @Test
    void partialAvailabilityAllowsOpeningOnlyTheAccessibleChapter() {
        Edt.run(() -> {
            openEmptyLibrary(ViewerTheme.LIGHT);
            importBatch(panel::mergeWorks);

            openChapters();

            checkUnavailableHint(true);
            checkPartialSelection();
        });
    }

    @ParameterizedTest(name = "Search for {0}")
    @CsvFileSource(resources = "/ui/library-search.csv")
    void searchesTitlesPathsAndDescriptions(String query, String expected) {
        Edt.run(() -> {
            openEmptyLibrary(ViewerTheme.LIGHT);
            importBatch(panel::mergeWorks);
            searchAndCheckTitles(query, expected);
        });
    }

    @ParameterizedTest(name = "Library controls in {0}")
    @CsvFileSource(resources = "/ui/library-actions.csv")
    void translatesSearchAndAdjacentEditAndRemoveButtons(String language, String search, String edit, String remove) {
        Edt.run(() -> {
            openEmptyLibrary(ViewerTheme.DARK);
            panel.showSnapshot(firstImport);
            selectLanguage(language);
            checkLibraryActions(search, edit, remove);
        });
    }

    @ParameterizedTest(name = "clear search after switching from {0} to {1}")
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

    @ParameterizedTest(name = "first import after switching from {0} to {1}")
    @CsvFileSource(resources = "/ui/library-themes.csv")
    void firstImportUsesTheThemeSelectedWhileTheLibraryWasEmpty(ViewerTheme initial, ViewerTheme selected) {
        Edt.run(() -> {
            openEmptyLibrary(initial);
            switchTheme(selected);
            panel.showSnapshot(firstImport);
            checkShelfBackground();
        });
    }

    @ParameterizedTest(name = "return from chapters after switching from {0} to {1}")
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
