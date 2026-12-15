package org.dustyroom.ui.library;

import org.dustyroom.be.models.state.ViewerTheme;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.library.LibraryPanelFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class LibraryPanelTest extends LibraryPanelFixture {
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
