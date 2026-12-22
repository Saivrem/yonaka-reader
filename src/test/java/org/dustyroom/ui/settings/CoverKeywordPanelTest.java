package org.dustyroom.ui.settings;

import org.dustyroom.be.library.CoverKeywords;
import org.dustyroom.ui.support.CoverKeywordDraft;
import org.dustyroom.ui.support.Edt;
import org.dustyroom.ui.support.SwingFixture;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvFileSource;

class CoverKeywordPanelTest extends SwingFixture {
    @ParameterizedTest(name = "{0}")
    @CsvFileSource(resources = "/ui/cover-keywords.csv")
    void editsTheOrderedCoverSearchList(String scenario, String saved, int selected, String input, String action,
                                       String expected, int nextSelection) {
        Edt.run(() -> {
            CoverKeywordPanel panel = new CoverKeywordPanel();
            panel.setCoverKeywords(CoverKeywords.fromText(saved));
            CoverKeywordDraft draft = new CoverKeywordDraft(panel);

            draft.edit(selected, input, action);

            draft.expectKeywords(expected, nextSelection, panel.getCoverKeywords());
        });
    }
}
