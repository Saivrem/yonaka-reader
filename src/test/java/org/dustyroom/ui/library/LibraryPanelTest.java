package org.dustyroom.ui.library;

import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.ui.support.library.LibraryPanelFixture;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;
import org.junit.jupiter.params.provider.ValueSource;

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
        withLibrary(ViewerTheme.LIGHT, () -> {
            openPartialSeries(visibility);

            panel.applyChecks(checkedSeries());

            expectAllChaptersAvailable();
            expectNoChecks(panel.pendingChecks());
        });
    }

    @Test
    void disconnectingASplitSeriesInvalidatesEarlierBatchResults() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            openPartialSeries("hidden");

            panel.applyChecks(disconnectedSeries());

            expectDisconnectedSeries();
            expectNoChecks(panel.pendingChecks());
        });
    }

    @Test
    void theLastImportBatchCompletesTheBookWithoutAnotherInspection() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            importFirstBatch("hidden");

            commitLastBatch(controller::committed);

            revealSeries();
            expectNoChecks(panel.pendingChecks());
            openChapters();
            expectAllChaptersAvailable();
        });
    }

    private void importFirstBatch(String visibility) {
        prepareSplitImport(visibility);
        commitFirstBatch(controller::committed);
        expectNoChecks(panel.pendingChecks());
    }

    private void openPartialSeries(String visibility) {
        importFirstBatch(visibility);
        revealSeries();
        expectPendingSeries(panel.pendingChecks());
        openChapters();
        expectFirstBatchAvailable();
        expectPendingSeries(panel.pendingChecks());
    }

    @Test
    void anUninspectedCardBecomesReadableWhenItsCheckCompletes() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            showUncheckedShelf();
            checkPendingCard();
            expectPendingBook(panel.pendingChecks());

            panel.applyChecks(firstImport);

            checkOriginalCard();
            expectNoChecks(panel.pendingChecks());
        });
    }

    @Test
    void unavailableFilterExcludesUncheckedBooksUntilTheResultArrives() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            showUncheckedShelf();
            selectUnavailable();
            checkNoCards();
            expectPendingBook(panel.pendingChecks());

            panel.applyChecks(firstImport);

            checkNoCards();
            expectNoChecks(panel.pendingChecks());
        });
    }

    @Test
    void hiddenShelfDefersCheckingTheCollection() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            showUncheckedShelf();
            hideShelf();

            expectNoChecks(panel.inspectionTargets(firstImport.getWorks()));
        });
    }

    private void showUncheckedShelf() {
        panel.showSnapshot(firstImport.getWorks(), beforeImport, beforeImport.getWorks(), beforeImport.getAvailable());
    }

    @ParameterizedTest(name = "Unavailable book in {0}")
    @CsvFileSource(resources = "/ui/library-unavailable.csv")
    void disconnectingTheOnlyChapterDisablesReadingUntilRefresh(String language, String status, String refresh) {
        withLibrary(ViewerTheme.DARK, () -> {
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
        withLibrary(ViewerTheme.LIGHT, () -> {
            panel.showSnapshot(interrupted);
            selectLanguage(language);

            checkBrokenCard(status, action);
        });
    }

    @Test
    void partialAvailabilityAllowsOpeningOnlyTheAccessibleChapter() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            importBatch(panel::mergeWorks);

            openChapters();

            checkUnavailableHint(true);
            checkPartialSelection();
        });
    }

    @ParameterizedTest(name = "Search for {0}")
    @CsvFileSource(resources = "/ui/library-search.csv")
    void searchesTitlesPathsAndDescriptions(String query, String expected) {
        withLibrary(ViewerTheme.LIGHT, () -> {
            importBatch(panel::mergeWorks);
            searchAndCheckTitles(query, expected);
        });
    }

    @ParameterizedTest(name = "Library controls in {0}")
    @CsvFileSource(resources = "/ui/library-actions.csv")
    void translatesSearchAndAdjacentEditAndRemoveButtons(String language, String search, String edit, String remove) {
        withLibrary(ViewerTheme.DARK, () -> {
            panel.showSnapshot(firstImport);
            selectLanguage(language);
            checkLibraryActions(search, edit, remove);
        });
    }

    @ParameterizedTest(name = "clear search after switching from {0} to {1}")
    @CsvFileSource(resources = "/ui/library-themes.csv")
    void clearingSearchRestoresFilteredBooksAfterThemeAndLanguageChanges(ViewerTheme initial, ViewerTheme selected) {
        withLibrary(initial, () -> {
            importBatch(panel::mergeWorks);
            searchUnreadBooks();
            switchTheme(selected);
            checkClearButtonTranslations();
            clearSearchAndCheckShelf();
        });
    }

    @Test
    void earlierChapterKeepsSelectionScrollOffsetAndKnownAvailability() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            openSelectedChapterList();
            insertEarlierChapter(panel::mergeWorks);
            checkChapterPositionAndAvailability();
        });
    }

    @Test
    void lateRefreshKeepsTheChapterSelectedInANewlyImportedSeries() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            openSelectedChapterList();
            panel.showSnapshot(beforeImport, committedSeries.getWorks(), committedSeries.getAvailable());
            checkChapterPositionAndAvailability();
        });
    }

    private void openSelectedChapterList() {
        panel.showSnapshot(existingSeries);
        selectChapterAndScroll();
    }

    @Test
    void importKeepsTheCurrentSearchFilterSortAndCover() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            panel.showSnapshot(firstImport);
            narrowAndSortShelf();
            importBatch(panel::mergeWorks);
            checkFilteredShelf();
        });
    }

    @Test
    void returningFromReadingShowsTheBooksImportedWhileTheShelfWasHidden() {
        withLibrary(ViewerTheme.LIGHT, () -> {
            panel.showSnapshot(firstImport);
            hideShelf();
            importBatch(panel::mergeWorks);
            checkDeferredUpdate();
        });
    }

    @ParameterizedTest(name = "first import after switching from {0} to {1}")
    @CsvFileSource(resources = "/ui/library-themes.csv")
    void firstImportUsesTheThemeSelectedWhileTheLibraryWasEmpty(ViewerTheme initial, ViewerTheme selected) {
        withLibrary(initial, () -> {
            switchTheme(selected);
            panel.showSnapshot(firstImport);
            checkShelfBackground();
        });
    }

    @ParameterizedTest(name = "return from chapters after switching from {0} to {1}")
    @CsvFileSource(resources = "/ui/library-themes.csv")
    void returningFromChaptersUsesTheThemeSelectedInDetails(ViewerTheme initial, ViewerTheme selected) {
        withLibrary(initial, () -> {
            panel.showSnapshot(firstImport);
            openChapters();
            switchTheme(selected);
            panel.showCollection();
            checkShelfBackground();
        });
    }
}
