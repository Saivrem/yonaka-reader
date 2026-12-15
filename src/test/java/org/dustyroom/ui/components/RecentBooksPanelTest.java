package org.dustyroom.ui.components;

import org.dustyroom.ui.support.library.RecentFixture;
import org.junit.jupiter.api.Test;

class RecentBooksPanelTest extends RecentFixture {
    @Test
    void missingBooksCanBeRemovedAndCoverUpdatesKeepExistingButtons() {
        showMissingBook();
        removeMissingBook();
        replaceCoverAndOpenSameButton();
        clearPanel();
    }

    @Test
    void groupTrashClearsEveryChapterOnTheCard() {
        showGroup();
        removeAllChapters();
    }
}
